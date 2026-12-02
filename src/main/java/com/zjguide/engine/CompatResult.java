package com.zjguide.engine;

/**
 * 单条兼容校验结果。
 *
 * @param ruleCode 对应 FR-CP-01～11
 * @param level    结论级别
 * @param message  可直接展示给用户的文案
 */
public record CompatResult(String ruleCode, CompatLevel level, String message) {
}
