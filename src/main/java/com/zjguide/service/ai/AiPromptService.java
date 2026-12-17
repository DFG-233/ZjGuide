package com.zjguide.service.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.AiPrompt;
import com.zjguide.domain.mapper.AiPromptMapper;
import com.zjguide.service.ai.dto.AiPromptSaveRequest;
import com.zjguide.service.ai.dto.AiPromptView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * AI 提示词版本管理（FR-AD-09）。
 *
 * <p>版本只增不改不删：新增版本由服务端生成，默认不启用；
 * 启用某个版本即切换当前生效版本，同一 code 下最多一个 enabled=1。</p>
 */
@Service
public class AiPromptService {

    private static final Logger log = LoggerFactory.getLogger(AiPromptService.class);

    public static final String CODE_PARSE = "PARSE";
    public static final String CODE_EXPLAIN = "EXPLAIN";
    private static final Set<String> CODES = Set.of(CODE_PARSE, CODE_EXPLAIN);
    private static final int MIN_CONTENT_LENGTH = 10;
    private static final int MAX_CONTENT_LENGTH = 8000;

    private final AiPromptMapper promptMapper;

    public AiPromptService(AiPromptMapper promptMapper) {
        this.promptMapper = promptMapper;
    }

    /** 列表：可按 code 过滤，按 code 升序、version 倒序。 */
    public List<AiPromptView> list(String code) {
        String normalized = StringUtils.hasText(code) ? normalizeCode(code) : null;
        LambdaQueryWrapper<AiPrompt> wrapper = new LambdaQueryWrapper<AiPrompt>()
                .eq(normalized != null, AiPrompt::getCode, normalized)
                .orderByAsc(AiPrompt::getCode)
                .orderByDesc(AiPrompt::getVersion);
        return promptMapper.selectList(wrapper).stream().map(this::toView).toList();
    }

    /** 按 id 查看单个版本。 */
    public AiPromptView get(Long id) {
        return toView(requireById(id));
    }

    /** 新增版本：版本号取 currentMax+1，保存后不自动启用。 */
    @Transactional
    public AiPromptView createVersion(AiPromptSaveRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请求不能为空");
        }
        String code = normalizeCode(request.getCode());
        String content = validateContent(request.getContent(), code);

        AiPrompt latest = promptMapper.selectOne(new LambdaQueryWrapper<AiPrompt>()
                .eq(AiPrompt::getCode, code)
                .orderByDesc(AiPrompt::getVersion)
                .last("limit 1"));
        int nextVersion = latest == null || latest.getVersion() == null ? 1 : latest.getVersion() + 1;

        AiPrompt prompt = new AiPrompt();
        prompt.setCode(code);
        prompt.setVersion(nextVersion);
        prompt.setContent(content);
        prompt.setEnabled(0);
        prompt.setCreatedAt(LocalDateTime.now());
        promptMapper.insert(prompt);
        return toView(prompt);
    }

    /** 启用/回滚到指定版本：事务内先清空同 code 其他启用标记，再启用目标。 */
    @Transactional
    public AiPromptView enable(Long id) {
        AiPrompt target = requireById(id);
        promptMapper.update(null, new LambdaUpdateWrapper<AiPrompt>()
                .eq(AiPrompt::getCode, target.getCode())
                .ne(AiPrompt::getId, target.getId())
                .set(AiPrompt::getEnabled, 0));
        target.setEnabled(1);
        promptMapper.updateById(target);
        return toView(target);
    }

    /**
     * 读取当前启用版本的内容；无启用版本或读取失败时回退内置默认提示词。
     *
     * <p>不缓存，每次调用实时读库，后台切换版本后下一次请求即生效。</p>
     */
    public String getActiveContent(String code) {
        String normalized = normalizeCodeLoose(code);
        if (normalized == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "提示词类型只能是 PARSE 或 EXPLAIN");
        }
        try {
            AiPrompt active = promptMapper.selectOne(new LambdaQueryWrapper<AiPrompt>()
                    .eq(AiPrompt::getCode, normalized)
                    .eq(AiPrompt::getEnabled, 1)
                    .orderByDesc(AiPrompt::getVersion)
                    .last("limit 1"));
            if (active != null && StringUtils.hasText(active.getContent())) {
                return active.getContent();
            }
        } catch (RuntimeException ex) {
            log.warn("读取启用提示词失败，回退默认提示词：code={}, error={}",
                    normalized, ex.getClass().getSimpleName());
        }
        return defaultContent(normalized);
    }

    /** 内置默认提示词。 */
    public static String defaultContent(String code) {
        return CODE_EXPLAIN.equals(normalizeCodeLoose(code))
                ? AiPromptDefaults.EXPLAIN : AiPromptDefaults.PARSE;
    }

    private AiPrompt requireById(Long id) {
        if (id == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "提示词 id 不能为空");
        }
        AiPrompt prompt = promptMapper.selectById(id);
        if (prompt == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "提示词版本不存在");
        }
        return prompt;
    }

    private String validateContent(String raw, String code) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "提示词内容不能为空");
        }
        String content = raw.trim();
        if (content.length() < MIN_CONTENT_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "提示词内容至少 " + MIN_CONTENT_LENGTH + " 个字符");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "提示词内容不能超过 " + MAX_CONTENT_LENGTH + " 个字符");
        }
        if (CODE_PARSE.equals(code)) {
            String lower = content.toLowerCase(Locale.ROOT);
            if (!lower.contains("json")) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "解析提示词必须要求模型输出 JSON");
            }
            if (!lower.contains("budget") || !lower.contains("purpose")) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "解析提示词必须包含 budget 与 purpose 字段说明");
            }
        }
        return content;
    }

    private String normalizeCode(String code) {
        String normalized = normalizeCodeLoose(code);
        if (normalized == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "提示词类型只能是 PARSE 或 EXPLAIN");
        }
        return normalized;
    }

    private static String normalizeCodeLoose(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        String upper = code.trim().toUpperCase(Locale.ROOT);
        return CODES.contains(upper) ? upper : null;
    }

    private AiPromptView toView(AiPrompt prompt) {
        String content = prompt.getContent() == null ? "" : prompt.getContent();
        return new AiPromptView(prompt.getId(), prompt.getCode(), prompt.getVersion(),
                content, prompt.getEnabled(), prompt.getCreatedAt(), content.length());
    }
}
