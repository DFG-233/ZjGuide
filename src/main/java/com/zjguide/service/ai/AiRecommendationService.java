package com.zjguide.service.ai;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.service.ai.dto.AiRecommendRequest;
import com.zjguide.service.ai.dto.AiRecommendResponse;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.ai.parser.LlmParser;
import com.zjguide.service.ai.parser.ParseResult;
import com.zjguide.service.ai.parser.RuleBasedParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * AI 推荐编排服务。
 *
 * <p>负责「输入 → 解析 → 回显 → 确认 → 生成」的流程推进。</p>
 *
 * <h2>解析策略（A02）</h2>
 * <p>优先用模型解析（{@link LlmParser}），不可用时回退到规则解析（{@link RuleBasedParser}）。
 * 回退发生时由 {@link ParseResult#fallback()} 显式标记，响应层据此设置 fallback 提示（A03）。</p>
 */
@Service
public class AiRecommendationService {

    private static final Logger log = LoggerFactory.getLogger(AiRecommendationService.class);

    /** 文本最大长度，与前端 maxlength 一致。 */
    public static final int MAX_TEXT_LENGTH = 500;

    /** 低于此置信度视为需要补全。 */
    public static final double CONFIDENCE_THRESHOLD = 0.6;

    private final AiCallLogRecorder callLogRecorder;
    private final LlmParser llmParser;
    private final RuleBasedParser ruleBasedParser;

    public AiRecommendationService(AiCallLogRecorder callLogRecorder,
                                   LlmParser llmParser,
                                   RuleBasedParser ruleBasedParser) {
        this.callLogRecorder = callLogRecorder;
        this.llmParser = llmParser;
        this.ruleBasedParser = ruleBasedParser;
    }

    /**
     * 处理推荐请求。
     *
     * @param userId  当前登录用户 id，非空。用于日志与额度控制
     * @param request 请求体
     * @return 推荐响应
     */
    public AiRecommendResponse recommend(Long userId, AiRecommendRequest request) {
        if (userId == null) {
            // 理论上拦截器已挡住，这里是最后一道防线
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先登录");
        }

        boolean userConfirmed = request.getRequirement() != null;
        ParseResult parsed = userConfirmed
                ? new ParseResult(request.getRequirement(), false)
                : parse(request.getText());
        AiRequirement requirement = parsed.requirement();

        refreshCompletion(requirement);

        AiRecommendResponse response = new AiRecommendResponse();
        response.setRequirement(requirement);
        response.setFallback(parsed.fallback());

        if (!requirement.isComplete()) {
            response.setStage(AiRecommendResponse.Stage.NEED_MORE_INFO);
            response.setNotice("还需要补充：" + describeMissing(requirement.getMissingFields()));
            return response;
        }

        if (!userConfirmed) {
            // 解析完整但用户尚未确认，先回显需求让其核对
            response.setStage(AiRecommendResponse.Stage.CONFIRMED);
            response.setNotice("请确认需求无误后生成方案");
            return response;
        }

        // 已确认，进入生成。方案由丙 R04 实现，此处返回占位
        response.setStage(AiRecommendResponse.Stage.RECOMMENDED);
        response.setBuilds(new ArrayList<>());
        response.setNotice("方案生成功能开发中，当前为占位展示");
        callLogRecorder.record(userId, request.getText(), requirement, "SUCCESS");
        return response;
    }

    /**
     * 解析需求：优先模型，失败回退规则。
     *
     * <p><strong>这条回退链是 A02 的核心</strong>：没有配置密钥、调用超时、
     * 模型返回非法 JSON 等情况都不会让用户看到错误，只是解析质量降级。
     *
     * <p>本方法显式返回 {@link ParseResult}：是否走了降级路径由 fallback 标记表达，
     * 不从置信度反推。空文本直接返回缺失字段，不算模型降级。</p>
     */
    ParseResult parse(String text) {
        if (!StringUtils.hasText(text)) {
            AiRequirement empty = new AiRequirement();
            empty.setConfidence(0.0);
            empty.setMissingFields(List.of("budget", "purpose"));
            return new ParseResult(empty, false);
        }

        Optional<AiRequirement> fromLlm = llmParser.parse(text);
        if (fromLlm.isPresent()) {
            log.debug("需求解析使用：llm");
            return new ParseResult(fromLlm.get(), false);
        }

        log.debug("需求解析使用：rule-based（模型不可用）");
        AiRequirement fromRule = ruleBasedParser.parse(text).orElseGet(() -> {
            AiRequirement fallback = new AiRequirement();
            fallback.setExtraNote(text.trim());
            fallback.setConfidence(0.0);
            return fallback;
        });
        return new ParseResult(fromRule, true);
    }

    /** 补全检测：把缺失项写入 missingFields。 */
    private void refreshCompletion(AiRequirement requirement) {
        List<String> missing = new ArrayList<>();
        if (requirement.getBudget() == null || requirement.getBudget() <= 0) {
            missing.add("budget");
        }
        if (requirement.getPurpose() == null || requirement.getPurpose() == Purpose.GENERAL) {
            missing.add("purpose");
        }
        if (requirement.getConfidence() == null || requirement.getConfidence() < CONFIDENCE_THRESHOLD) {
            if (missing.isEmpty()) {
                missing.add("description");
            }
        }
        requirement.setMissingFields(missing);
    }

    private String describeMissing(List<String> missing) {
        List<String> labels = new ArrayList<>();
        for (String field : missing) {
            switch (field) {
                case "budget" -> labels.add("预算");
                case "purpose" -> labels.add("用途（办公/游戏/剪辑）");
                case "description" -> labels.add("更具体的需求描述");
                default -> labels.add(field);
            }
        }
        return String.join("、", labels);
    }
}
