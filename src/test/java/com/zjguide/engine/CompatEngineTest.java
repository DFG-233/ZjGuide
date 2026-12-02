package com.zjguide.engine;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 兼容引擎骨架测试。
 *
 * <p>规则实现后，每条规则至少补充：通过、阻断、临界值、参数缺失四类样例。
 * 当前仅验证 11 条规则编号登记完整，便于团队按编号逐条补齐。</p>
 */
class CompatEngineTest {

    private final CompatEngine engine = new CompatEngine();

    @Test
    void ruleCodesShouldCoverElevenRules() {
        assertEquals(11, CompatEngine.RULE_CODES.size());
        assertTrue(CompatEngine.RULE_CODES.contains("FR-CP-01"));
        assertTrue(CompatEngine.RULE_CODES.contains("FR-CP-11"));
    }

    @Test
    void emptySelectionShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of());
        assertTrue(results.stream().noneMatch(r -> r.level() == CompatLevel.OK),
                "缺件时不得给出通过结论");
    }
}
