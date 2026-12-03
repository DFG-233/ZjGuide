package com.zjguide.engine;

import com.zjguide.domain.entity.Hardware;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FR-CP-01 CPU 与主板插槽校验测试。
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
        CompatResult result = onlyResult(results);
        assertEquals("FR-CP-01", result.ruleCode());
        assertTrue(result.level() != CompatLevel.OK, "缺件时不得给出通过结论");
    }

    @Test
    void sameSocketShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"socket\":\"AM5\"}")));
        CompatResult result = onlyResult(results);
        assertEquals("FR-CP-01", result.ruleCode());
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void differentSocketShouldBlock() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"socket\":\"LGA1700\"}")));
        CompatResult result = onlyResult(results);
        assertEquals("FR-CP-01", result.ruleCode());
        assertEquals(CompatLevel.BLOCK, result.level());
        assertEquals("CPU 插槽与主板插槽不匹配", result.message());
    }

    @Test
    void nullSocketShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"socket\":null}")));
        CompatResult result = onlyResult(results);
        assertEquals("FR-CP-01", result.ruleCode());
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingSocketKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{}")));
        CompatResult result = onlyResult(results);
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void invalidCompatTagsShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "not-json")));
        CompatResult result = onlyResult(results);
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    private CompatResult onlyResult(List<CompatResult> results) {
        assertEquals(1, results.size());
        return results.get(0);
    }

    private Hardware hardware(String category, String compatTags) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setCompatTags(compatTags);
        return hardware;
    }
}
