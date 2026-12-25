package com.zjguide.engine;

import com.zjguide.domain.entity.Hardware;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FR-CP-01～FR-CP-11 兼容规则测试。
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
        assertEquals(11, results.size());
        assertTrue(results.stream().noneMatch(r -> r.level() == CompatLevel.OK), "缺件时不得给出通过结论");
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-01").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-02").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-03").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-04").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-05").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-06").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-07").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-08").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-09").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-10").level());
        assertEquals(CompatLevel.WARN, resultByRuleCode(results, "FR-CP-11").level());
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

    @Test
    void shorterGpuShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"lengthMm\":230}"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":330}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void stringGpuLengthShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"lengthMm\":\"230\"}"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":330}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡长度或机箱限长信息无法判断", result.message());
    }

    @Test
    void equalGpuLengthShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"lengthMm\":300}"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":300}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void longerGpuShouldBlock() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"lengthMm\":320}"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":300}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.BLOCK, result.level());
        assertEquals("显卡长度超出机箱限长", result.message());
    }

    @Test
    void missingGpuForLengthShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":330}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingCaseForLengthShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"lengthMm\":230}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingGpuLengthKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{}"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":330}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡长度或机箱限长信息无法判断", result.message());
    }

    @Test
    void invalidGpuLengthShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"lengthMm\":\"abc\"}"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":330}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡长度或机箱限长信息无法判断", result.message());
    }

    @Test
    void nonPositiveGpuLengthShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"lengthMm\":0}"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":330}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡长度或机箱限长信息无效，无法判断", result.message());
    }

    @Test
    void invalidCaseLimitShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"lengthMm\":230}"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":null}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡长度或机箱限长信息无法判断", result.message());
    }

    @Test
    void invalidJsonForGpuLengthShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "not-json"),
                Slot.CASE, hardware("CASE", "{\"maxGpuLengthMm\":330}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-04");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡长度或机箱限长信息无法判断", result.message());
    }

    @Test
    void shorterCoolerShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "{\"heightMm\":155}"),
                Slot.CASE, hardware("CASE", "{\"maxCoolerHeightMm\":160}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void equalCoolerHeightShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "{\"heightMm\":160}"),
                Slot.CASE, hardware("CASE", "{\"maxCoolerHeightMm\":160}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void tallerCoolerShouldBlock() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "{\"heightMm\":160}"),
                Slot.CASE, hardware("CASE", "{\"maxCoolerHeightMm\":158}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.BLOCK, result.level());
        assertEquals("散热器高度超过机箱限高", result.message());
    }

    @Test
    void missingCoolerForHeightShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CASE, hardware("CASE", "{\"maxCoolerHeightMm\":160}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingCaseForHeightShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "{\"heightMm\":155}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingCoolerHeightKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "{}"),
                Slot.CASE, hardware("CASE", "{\"maxCoolerHeightMm\":160}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("散热器高度或机箱限高信息无法判断", result.message());
    }

    @Test
    void stringCoolerHeightShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "{\"heightMm\":\"155\"}"),
                Slot.CASE, hardware("CASE", "{\"maxCoolerHeightMm\":160}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("散热器高度或机箱限高信息无法判断", result.message());
    }

    @Test
    void nonPositiveCaseLimitShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "{\"heightMm\":155}"),
                Slot.CASE, hardware("CASE", "{\"maxCoolerHeightMm\":0}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("散热器高度或机箱限高信息无效，无法判断", result.message());
    }

    @Test
    void invalidJsonForCoolerHeightShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "not-json"),
                Slot.CASE, hardware("CASE", "{\"maxCoolerHeightMm\":160}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-05");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("散热器高度或机箱限高信息无法判断", result.message());
    }

    @Test
    void supportedCoolerSocketShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.COOLER, hardware("COOLER", "{\"supportedSockets\":[\"AM5\",\"AM4\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-06");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void singleSupportedSocketShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"LGA1700\"}"),
                Slot.COOLER, hardware("COOLER", "{\"supportedSockets\":[\"LGA1700\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-06");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void unsupportedCoolerSocketShouldBlock() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"LGA1700\"}"),
                Slot.COOLER, hardware("COOLER", "{\"supportedSockets\":[\"AM5\",\"AM4\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-06");
        assertEquals(CompatLevel.BLOCK, result.level());
        assertEquals("散热器不支持当前 CPU 插槽", result.message());
    }

    @Test
    void missingCpuForSocketShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.COOLER, hardware("COOLER", "{\"supportedSockets\":[\"AM5\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-06");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingCoolerForSocketShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-06");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingCpuSocketKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{}"),
                Slot.COOLER, hardware("COOLER", "{\"supportedSockets\":[\"AM5\"]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-06");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("CPU 插槽或散热器支持插槽信息无法判断", result.message());
    }

    @Test
    void emptySupportedSocketsShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.COOLER, hardware("COOLER", "{\"supportedSockets\":[]}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-06");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("CPU 插槽或散热器支持插槽信息无法判断", result.message());
    }

    @Test
    void invalidSupportedSocketsShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"socket\":\"AM5\"}"),
                Slot.COOLER, hardware("COOLER", "{\"supportedSockets\":\"AM5\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-06");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("CPU 插槽或散热器支持插槽信息无法判断", result.message());
    }

    @Test
    void sufficientPsuShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"tdp\":65}"),
                Slot.GPU, hardware("GPU", "{\"tdp\":145}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":650}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void exactRequiredPowerShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"tdp\":65}"),
                Slot.GPU, hardware("GPU", "{\"tdp\":145}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":405}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void insufficientPsuShouldBlock() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"tdp\":65}"),
                Slot.GPU, hardware("GPU", "{\"tdp\":145}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":400}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.BLOCK, result.level());
        assertEquals("电源功率不足以支撑整机功耗", result.message());
    }

    @Test
    void oddRequiredPowerShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"tdp\":65}"),
                Slot.GPU, hardware("GPU", "{\"tdp\":120}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":368}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void missingCpuForPowerShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"tdp\":145}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":650}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingGpuForPowerShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"tdp\":65}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":650}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingPsuForPowerShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"tdp\":65}"),
                Slot.GPU, hardware("GPU", "{\"tdp\":145}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingTdpKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{}"),
                Slot.GPU, hardware("GPU", "{\"tdp\":145}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":650}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("CPU/GPU TDP 或电源功率信息无法判断", result.message());
    }

    @Test
    void stringTdpShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"tdp\":\"65\"}"),
                Slot.GPU, hardware("GPU", "{\"tdp\":145}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":650}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("CPU/GPU TDP 或电源功率信息无法判断", result.message());
    }

    @Test
    void nonPositiveWattageShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.CPU, hardware("CPU", "{\"tdp\":65}"),
                Slot.GPU, hardware("GPU", "{\"tdp\":145}"),
                Slot.PSU, hardware("PSU", "{\"wattage\":0}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-07");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("CPU/GPU TDP 或电源功率信息无效，无法判断", result.message());
    }

    @Test
    void enoughPsu8PinShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"powerConnector8pinCount\":1}"),
                Slot.PSU, hardware("PSU", "{\"pcie8pinCount\":2}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-08");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void equalPsu8PinShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"powerConnector8pinCount\":2}"),
                Slot.PSU, hardware("PSU", "{\"pcie8pinCount\":2}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-08");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void insufficientPsu8PinShouldWarn() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"powerConnector8pinCount\":1}"),
                Slot.PSU, hardware("PSU", "{\"pcie8pinCount\":0}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-08");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("电源 8pin 供电接口数量不足", result.message());
    }

    @Test
    void zeroRequired8PinShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"powerConnector8pinCount\":0}"),
                Slot.PSU, hardware("PSU", "{\"pcie8pinCount\":0}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-08");
        assertEquals(CompatLevel.OK, result.level());
        assertEquals("显卡不需要外接 8pin 供电", result.message());
    }

    @Test
    void missingGpuFor8PinShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.PSU, hardware("PSU", "{\"pcie8pinCount\":2}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-08");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingPsuFor8PinShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"powerConnector8pinCount\":1}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-08");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void string8PinCountShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"powerConnector8pinCount\":\"1\"}"),
                Slot.PSU, hardware("PSU", "{\"pcie8pinCount\":2}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-08");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡或电源 8pin 供电信息无法判断", result.message());
    }

    @Test
    void negative8PinCountShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, hardware("GPU", "{\"powerConnector8pinCount\":1}"),
                Slot.PSU, hardware("PSU", "{\"pcie8pinCount\":-1}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-08");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡或电源 8pin 供电信息无效，无法判断", result.message());
    }

    @Test
    void monitorNotSelectedShouldWarnNotOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.GPU, gpuWithScore(60)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("不触发"));
    }

    @Test
    void resolution1080PShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"1080P\"}"),
                Slot.GPU, gpuWithScore(60)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void score2KAtThresholdShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"2K\"}"),
                Slot.GPU, gpuWithScore(40)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void lowScore2KShouldWarnBottleneck() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"2K\"}"),
                Slot.GPU, gpuWithScore(30)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显示器分辨率可能对显卡造成瓶颈", result.message());
    }

    @Test
    void score4KAtThresholdShouldPass() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"4K\"}"),
                Slot.GPU, gpuWithScore(60)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void lowScore4KShouldWarnBottleneck() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"4K\"}"),
                Slot.GPU, gpuWithScore(30)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显示器分辨率可能对显卡造成瓶颈", result.message());
    }

    @Test
    void missingGpuForMonitorPerfShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"2K\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("缺少显卡信息，无法判断", result.message());
    }

    @Test
    void missingResolutionKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{}"),
                Slot.GPU, gpuWithScore(60)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显示器分辨率信息无法判断", result.message());
    }

    @Test
    void invalidResolutionShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"FHD\"}"),
                Slot.GPU, gpuWithScore(60)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显示器分辨率信息无法判断", result.message());
    }

    @Test
    void invalidJsonForResolutionShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "not-json"),
                Slot.GPU, gpuWithScore(60)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显示器分辨率信息无法判断", result.message());
    }

    @Test
    void nullPerfScoreShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"2K\"}"),
                Slot.GPU, hardware("GPU", "{}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡性能分信息无效，无法判断", result.message());
    }

    @Test
    void negativePerfScoreShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"2K\"}"),
                Slot.GPU, gpuWithScore(-1)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡性能分信息无效，无法判断", result.message());
    }

    @Test
    void aboveRangePerfScoreShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MONITOR, hardware("MONITOR", "{\"resolution\":\"4K\"}"),
                Slot.GPU, gpuWithScore(101)));
        CompatResult result = resultByRuleCode(results, "FR-CP-09");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("显卡性能分信息无效，无法判断", result.message());
    }

    @Test
    void singleRamShouldWarnDualChannel() {
        List<CompatResult> results = engine.check(
                Map.of(Slot.RAM, hardware("RAM", "{\"memoryType\":\"DDR5\"}")),
                Map.of(Slot.RAM, 1));
        CompatResult result = resultByRuleCode(results, "FR-CP-10");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("建议使用两条内存组建双通道", result.message());
    }

    @Test
    void twoRamShouldPassDualChannel() {
        List<CompatResult> results = engine.check(
                Map.of(Slot.RAM, hardware("RAM", "{\"memoryType\":\"DDR5\"}")),
                Map.of(Slot.RAM, 2));
        CompatResult result = resultByRuleCode(results, "FR-CP-10");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void fourRamShouldPassDualChannel() {
        List<CompatResult> results = engine.check(
                Map.of(Slot.RAM, hardware("RAM", "{\"memoryType\":\"DDR5\"}")),
                Map.of(Slot.RAM, 4));
        CompatResult result = resultByRuleCode(results, "FR-CP-10");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void missingQuantityDefaultsToOneShouldWarn() {
        List<CompatResult> results = engine.check(
                Map.of(Slot.RAM, hardware("RAM", "{\"memoryType\":\"DDR5\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-10");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("建议使用两条内存组建双通道", result.message());
    }

    @Test
    void zeroRamQuantityShouldNotReportOk() {
        List<CompatResult> results = engine.check(
                Map.of(Slot.RAM, hardware("RAM", "{\"memoryType\":\"DDR5\"}")),
                Map.of(Slot.RAM, 0));
        CompatResult result = resultByRuleCode(results, "FR-CP-10");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("内存条数信息无效，无法判断", result.message());
    }

    @Test
    void negativeRamQuantityShouldNotReportOk() {
        List<CompatResult> results = engine.check(
                Map.of(Slot.RAM, hardware("RAM", "{\"memoryType\":\"DDR5\"}")),
                Map.of(Slot.RAM, -1));
        CompatResult result = resultByRuleCode(results, "FR-CP-10");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("内存条数信息无效，无法判断", result.message());
    }

    @Test
    void missingRamShouldWarnNotOk() {
        List<CompatResult> results = engine.check(Map.of());
        CompatResult result = resultByRuleCode(results, "FR-CP-10");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("不触发"));
    }

    @Test
    void enoughM2SlotsShouldPass() {
        List<CompatResult> results = engine.check(
                Map.of(
                        Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":2}"),
                        Slot.SSD, hardware("SSD", "{\"interface\":\"M2\"}")),
                Map.of(Slot.SSD, 1));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void equalM2SlotsShouldPass() {
        List<CompatResult> results = engine.check(
                Map.of(
                        Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":2}"),
                        Slot.SSD, hardware("SSD", "{\"interface\":\"M2\"}")),
                Map.of(Slot.SSD, 2));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void insufficientM2SlotsShouldWarn() {
        List<CompatResult> results = engine.check(
                Map.of(
                        Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":1}"),
                        Slot.SSD, hardware("SSD", "{\"interface\":\"M2\"}")),
                Map.of(Slot.SSD, 2));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("主板 M.2 接口数量少于固态数量", result.message());
    }

    @Test
    void sataSsdShouldNotCount() {
        List<CompatResult> results = engine.check(
                Map.of(
                        Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":1}"),
                        Slot.SSD, hardware("SSD", "{\"interface\":\"SATA\"}")),
                Map.of(Slot.SSD, 3));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.OK, result.level());
        assertEquals("固态为 SATA 接口，不占用 M.2 接口", result.message());
    }

    @Test
    void missingQuantityDefaultsToOneShouldPassForM2() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":1}"),
                Slot.SSD, hardware("SSD", "{\"interface\":\"M2\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.OK, result.level());
    }

    @Test
    void missingMotherboardForM2ShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.SSD, hardware("SSD", "{\"interface\":\"M2\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("无法判断"));
    }

    @Test
    void missingSsdForM2ShouldWarnNotOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":2}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.WARN, result.level());
        assertTrue(result.message().contains("不触发"));
    }

    @Test
    void missingM2SlotsKeyShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{}"),
                Slot.SSD, hardware("SSD", "{\"interface\":\"M2\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("主板 M.2 接口数量信息无法判断", result.message());
    }

    @Test
    void invalidM2SlotsShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":-1}"),
                Slot.SSD, hardware("SSD", "{\"interface\":\"M2\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("主板 M.2 接口数量信息无效，无法判断", result.message());
    }

    @Test
    void missingInterfaceShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":2}"),
                Slot.SSD, hardware("SSD", "{}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("固态接口信息无法判断", result.message());
    }

    @Test
    void invalidInterfaceShouldNotReportOk() {
        List<CompatResult> results = engine.check(Map.of(
                Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":2}"),
                Slot.SSD, hardware("SSD", "{\"interface\":\"NvMe\"}")));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("固态接口信息无效，无法判断", result.message());
    }

    @Test
    void zeroSsdQuantityShouldNotReportOk() {
        List<CompatResult> results = engine.check(
                Map.of(
                        Slot.MOTHERBOARD, hardware("MOTHERBOARD", "{\"m2Slots\":2}"),
                        Slot.SSD, hardware("SSD", "{\"interface\":\"M2\"}")),
                Map.of(Slot.SSD, 0));
        CompatResult result = resultByRuleCode(results, "FR-CP-11");
        assertEquals(CompatLevel.WARN, result.level());
        assertEquals("固态数量信息无效，无法判断", result.message());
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

    private Hardware gpuWithScore(int perfScore) {
        Hardware hardware = hardware("GPU", "{}");
        hardware.setPerfScore(perfScore);
        return hardware;
    }
}
