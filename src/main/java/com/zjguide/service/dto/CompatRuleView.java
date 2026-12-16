package com.zjguide.service.dto;

/**
 * 规则管理对外视图。字段与 compat_rule 表一一对应。
 *
 * @param id             主键
 * @param code           规则编号，如 FR-CP-01
 * @param level          BLOCK / WARN
 * @param cond           阈值参数 JSON 字符串
 * @param messageTemplate 展示文案
 * @param enabled        1 启用 / 0 停用
 */
public record CompatRuleView(Long id, String code, String level, String cond,
                             String messageTemplate, Integer enabled) {
}
