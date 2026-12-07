package com.zjguide.engine;

import com.zjguide.domain.entity.Hardware;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FR-CP-01、FR-CP-02 与 FR-CP-03 兼容规则测试。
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
        assertEquals(3, results.size());
        assertTrue(results.stream().noneMatch(r -> r.level() == CompatLevel.OK), "缺件时不得给出通过结论");
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-01").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-02").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-03").level());
    }

    @Test
    void sameSocketShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"socket\":\"AM5\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-01");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void differentSocketShouldBlock() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"socket\":\"LGA1700\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-01");
        assertEquals(CompatLevel.BLOCK, result.level());
        assertEquals("CPU 插槽与主板插槽不匹配", result.message());
    }

    @Test
    void nullSocketShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"socket\":null}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-01");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingSocketKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-01");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void sameMemoryTypeShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"memoryType\":\"DDR5\"}"),
                Slot.RAM, hardware("RAM", "{\"memoryType\":\"DDR5\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-02");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void differentMemoryTypeShouldBlock() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"memoryType\":\"DDR5\"}"),
                Slot.RAM, hardware("RAM", "{\"memoryType\":\"DDR4\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-02");
        assertEquals(CompatLevel.BLOCK, result.level());
        assertEquals("内存代数与主板内存类型不匹配", result.message());
    }

    @Test
    void nullMemoryTypeShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"memoryType\":\"DDR5\"}"),
                Slot.RAM, hardware("RAM", "{\"memoryType\":null}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-02");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingMemoryTypeKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"memoryType\":\"DDR5\"}"),
                Slot.RAM, hardware("RAM", "{}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-02");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingRamShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"memoryType\":\"DDR5\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-02");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void supportedFormFactorShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"formFactor\":\"MATX\"}"),
                Slot.CASE, hardware("CASE", "{\"supportedFormFactors\":[\"MATX\",\"ITX\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-03");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void unsupportedFormFactorShouldBlock() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"formFactor\":\"MATX\"}"),
                Slot.CASE, hardware("CASE", "{\"supportedFormFactors\":[\"ITX\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-03");
        assertEquals(CompatLevel.BLOCK, result.level());
        assertEquals("主板板型与机箱支持板型不匹配", result.message());
    }

    @Test
    void itxBoundaryShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"formFactor\":\"ITX\"}"),
                Slot.CASE, hardware("CASE", "{\"supportedFormFactors\":[\"ITX\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-03");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void nullFormFactorShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"formFactor\":null}"),
                Slot.CASE, hardware("CASE", "{\"supportedFormFactors\":[\"MATX\",\"ITX\",\"ATX\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-03");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void emptySupportedFormFactorsShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"formFactor\":\"MATX\"}"),
                Slot.CASE, hardware("CASE", "{\"supportedFormFactors\":[]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-03");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingCaseShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"formFactor\":\"MATX\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-03");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    private CompatResult resultByRuleCode(List<CompatResult> results, String ruleCode) {
        return results.stream()
                .filter(r -> ruleCode.equals(r.ruleCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少规则结果：" + ruleCode));
    }

    private Hardware hardware(String category, String compatTags) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setCompatTags(compatTags);
        return hardware;
    }
}
