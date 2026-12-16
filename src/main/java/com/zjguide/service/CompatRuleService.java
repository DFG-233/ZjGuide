package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.CompatRule;
import com.zjguide.domain.mapper.CompatRuleMapper;
import com.zjguide.service.dto.CompatRuleView;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 兼容规则管理业务（FR-CP-12、FR-AD-06）。
 *
 * <p>只维护阈值(cond)、文案(messageTemplate)与开关(enabled)；判定逻辑固定在
 * {@code CompatEngine} 代码中。本类不解析 cond 为可执行表达式，保存时对 cond
 * 做 JSON 结构与危险字符串校验，防止配置被当作脚本/模板执行（防注入）。</p>
 */
@Service
public class CompatRuleService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_MESSAGE_LENGTH = 500;

    /** cond 字符串值中禁止出现的模式，防止后续被当作表达式/脚本执行。 */
    private static final String[] FORBIDDEN_PATTERNS = {"${", "#{", "eval(", "javascript:", ";"};

    private final CompatRuleMapper mapper;

    public CompatRuleService(CompatRuleMapper mapper) {
        this.mapper = mapper;
    }

    /** 按 code 升序列出全部规则。 */
    public List<CompatRuleView> list() {
        return mapper.selectList(new LambdaQueryWrapper<CompatRule>().orderByAsc(CompatRule::getCode))
                .stream()
                .map(this::toView)
                .collect(Collectors.toList());
    }

    /** 修改阈值 cond。 */
    public CompatRuleView updateCond(String code, String cond) {
        validateCond(cond);
        CompatRule rule = requireByCode(code);
        rule.setCond(cond);
        mapper.updateById(rule);
        return toView(rule);
    }

    /** 修改展示文案。 */
    public CompatRuleView updateMessage(String code, String messageTemplate) {
        if (messageTemplate == null || messageTemplate.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文案不能为空");
        }
        if (messageTemplate.length() > MAX_MESSAGE_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文案不能超过 " + MAX_MESSAGE_LENGTH + " 个字符");
        }
        CompatRule rule = requireByCode(code);
        rule.setMessageTemplate(messageTemplate);
        mapper.updateById(rule);
        return toView(rule);
    }

    /** 启停：enabled 只能是 0 或 1。 */
    public CompatRuleView updateEnabled(String code, Integer enabled) {
        if (enabled == null || (enabled != 0 && enabled != 1)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "enabled 只能为 0 或 1");
        }
        CompatRule rule = requireByCode(code);
        rule.setEnabled(enabled);
        mapper.updateById(rule);
        return toView(rule);
    }

    private CompatRule requireByCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "规则编号不能为空");
        }
        CompatRule rule = mapper.selectOne(
                new LambdaQueryWrapper<CompatRule>().eq(CompatRule::getCode, code.trim()));
        if (rule == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "规则不存在：" + code);
        }
        return rule;
    }

    private void validateCond(String cond) {
        if (cond == null || cond.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "阈值不能为空");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(cond);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "阈值必须是合法 JSON 对象");
        }
        if (root == null || !root.isObject()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "阈值必须是合法 JSON 对象");
        }
        rejectForbidden(root);
    }

    private void rejectForbidden(JsonNode node) {
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> rejectForbidden(entry.getValue()));
        } else if (node.isArray()) {
            node.forEach(this::rejectForbidden);
        } else if (node.isTextual()) {
            String value = node.asText();
            for (String pattern : FORBIDDEN_PATTERNS) {
                if (value.contains(pattern)) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "阈值包含不允许的内容：" + pattern);
                }
            }
        }
    }

    private CompatRuleView toView(CompatRule rule) {
        return new CompatRuleView(rule.getId(), rule.getCode(), rule.getLevel(), rule.getCond(),
                rule.getMessageTemplate(), rule.getEnabled());
    }
}
