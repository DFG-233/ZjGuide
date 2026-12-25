package com.zjguide.engine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.domain.entity.Hardware;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 兼容校验引擎。
 *
 * <p>职责与约束：</p>
 * <ul>
 *   <li>判定逻辑写在本类及规则实现中，数据库只存阈值、开关与文案；</li>
 *   <li>不得解析或执行数据库中的任意表达式（防注入）；</li>
 *   <li>未选满九件时必须能给出「已知部分」的结论，不能把缺件当成通过。</li>
 * </ul>
 *
 * <p>当前实现 FR-CP-01～FR-CP-11 全部 11 条规则：CPU 与主板插槽、内存代数、主板板型与机箱、显卡长度、散热器高度、散热器插槽、电源功率、电源 8pin 供电、显示器分辨率与显卡性能、内存双通道建议、主板 M.2 接口数量校验。</p>
 */
@Component
public class CompatEngine {

    private static final String RULE_CPU_SOCKET = "FR-CP-01";
    private static final String RULE_MEMORY_TYPE = "FR-CP-02";
    private static final String RULE_FORM_FACTOR = "FR-CP-03";
    private static final String RULE_GPU_LENGTH = "FR-CP-04";
    private static final String RULE_COOLER_HEIGHT = "FR-CP-05";
    private static final String RULE_COOLER_SOCKET = "FR-CP-06";
    private static final String RULE_PSU_POWER = "FR-CP-07";
    private static final String RULE_PSU_8PIN = "FR-CP-08";
    private static final String RULE_MONITOR_PERFORMANCE = "FR-CP-09";
    private static final String RULE_DUAL_CHANNEL = "FR-CP-10";
    private static final String RULE_M2_SLOTS = "FR-CP-11";
    /** FR-CP-09 阈值：2K/4K 最低显卡性能分，与 V9 迁移后的 compat_rule.cond 一致。 */
    private static final int MIN_SCORE_2K = 40;
    private static final int MIN_SCORE_4K = 60;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 需求 FR-CP-01～11，共 11 条判定规则：7 block + 4 warn。 */
    public static final List<String> RULE_CODES = List.of(
            "FR-CP-01", "FR-CP-02", "FR-CP-03", "FR-CP-04", "FR-CP-05", "FR-CP-06",
            "FR-CP-07", "FR-CP-08", "FR-CP-09", "FR-CP-10", "FR-CP-11");

    /**
     * 对当前已选配件执行兼容校验，数量默认按 1 处理。
     *
     * @param selected 已选槽位与硬件的映射，允许缺项
     * @return 逐条结果；无结论的规则不应返回 OK
     */
    public List<CompatResult> check(Map<Slot, Hardware> selected) {
        return check(selected, Map.of());
    }

    /**
     * 对当前已选配件执行兼容校验。
     *
     * @param selected   已选槽位与硬件的映射，允许缺项
     * @param quantities 各槽位数量，供 FR-CP-10/11 等按数量判断的规则使用
     * @return 逐条结果；无结论的规则不应返回 OK
     */
    public List<CompatResult> check(Map<Slot, Hardware> selected, Map<Slot, Integer> quantities) {
        Map<Slot, Hardware> slots = new EnumMap<>(Slot.class);
        if (selected != null) {
            slots.putAll(selected);
        }
        List<CompatResult> results = new ArrayList<>();
        results.add(checkCpuSocket(slots));
        results.add(checkMemoryType(slots));
        results.add(checkFormFactor(slots));
        results.add(checkGpuLength(slots));
        results.add(checkCoolerHeight(slots));
        results.add(checkCoolerSocket(slots));
        results.add(checkPsuPower(slots));
        results.add(checkPsu8Pin(slots));
        results.add(checkMonitorPerformance(slots));
        results.add(checkDualChannel(slots, quantities));
        results.add(checkM2Slots(slots, quantities));
        return results;
    }

    private CompatResult checkCpuSocket(Map<Slot, Hardware> slots) {
        Hardware cpu = slots.get(Slot.CPU);
        Hardware motherboard = slots.get(Slot.MOTHERBOARD);
        if (cpu == null || motherboard == null) {
            return new CompatResult(RULE_CPU_SOCKET, CompatLevel.WARN, "缺少 CPU 或主板信息，无法判断");
        }
        String cpuSocket = readCompatString(cpu, "socket");
        String motherboardSocket = readCompatString(motherboard, "socket");
        if (cpuSocket == null || motherboardSocket == null) {
            return new CompatResult(RULE_CPU_SOCKET, CompatLevel.WARN, "缺少插槽信息，无法判断");
        }
        if (!cpuSocket.equals(motherboardSocket)) {
            return new CompatResult(RULE_CPU_SOCKET, CompatLevel.BLOCK, "CPU 插槽与主板插槽不匹配");
        }
        return new CompatResult(RULE_CPU_SOCKET, CompatLevel.OK, "CPU 与主板插槽匹配");
    }

    private CompatResult checkMemoryType(Map<Slot, Hardware> slots) {
        Hardware motherboard = slots.get(Slot.MOTHERBOARD);
        Hardware ram = slots.get(Slot.RAM);
        if (motherboard == null || ram == null) {
            return new CompatResult(RULE_MEMORY_TYPE, CompatLevel.WARN, "缺少主板或内存信息，无法判断");
        }
        String motherboardMemoryType = readCompatString(motherboard, "memoryType");
        String ramMemoryType = readCompatString(ram, "memoryType");
        if (motherboardMemoryType == null || ramMemoryType == null) {
            return new CompatResult(RULE_MEMORY_TYPE, CompatLevel.WARN, "缺少内存类型信息，无法判断");
        }
        if (!motherboardMemoryType.equals(ramMemoryType)) {
            return new CompatResult(RULE_MEMORY_TYPE, CompatLevel.BLOCK, "内存代数与主板内存类型不匹配");
        }
        return new CompatResult(RULE_MEMORY_TYPE, CompatLevel.OK, "内存代数与主板内存类型匹配");
    }

    private CompatResult checkFormFactor(Map<Slot, Hardware> slots) {
        Hardware motherboard = slots.get(Slot.MOTHERBOARD);
        Hardware pcCase = slots.get(Slot.CASE);
        if (motherboard == null || pcCase == null) {
            return new CompatResult(RULE_FORM_FACTOR, CompatLevel.WARN, "缺少主板或机箱信息，无法判断");
        }
        String motherboardFormFactor = readCompatString(motherboard, "formFactor");
        Set<String> supportedFormFactors = readCompatStringSet(pcCase, "supportedFormFactors");
        if (motherboardFormFactor == null || supportedFormFactors == null || supportedFormFactors.isEmpty()) {
            return new CompatResult(RULE_FORM_FACTOR, CompatLevel.WARN, "缺少主板板型或机箱支持板型信息，无法判断");
        }
        if (!supportedFormFactors.contains(motherboardFormFactor)) {
            return new CompatResult(RULE_FORM_FACTOR, CompatLevel.BLOCK, "主板板型与机箱支持板型不匹配");
        }
        return new CompatResult(RULE_FORM_FACTOR, CompatLevel.OK, "主板板型与机箱支持板型匹配");
    }

    private CompatResult checkGpuLength(Map<Slot, Hardware> slots) {
        Hardware gpu = slots.get(Slot.GPU);
        Hardware pcCase = slots.get(Slot.CASE);
        if (gpu == null || pcCase == null) {
            return new CompatResult(RULE_GPU_LENGTH, CompatLevel.WARN, "缺少显卡或机箱信息，无法判断");
        }
        Integer gpuLengthMm = readCompatInt(gpu, "lengthMm");
        Integer maxGpuLengthMm = readCompatInt(pcCase, "maxGpuLengthMm");
        if (gpuLengthMm == null || maxGpuLengthMm == null) {
            return new CompatResult(RULE_GPU_LENGTH, CompatLevel.WARN, "显卡长度或机箱限长信息无法判断");
        }
        if (gpuLengthMm <= 0 || maxGpuLengthMm <= 0) {
            return new CompatResult(RULE_GPU_LENGTH, CompatLevel.WARN, "显卡长度或机箱限长信息无效，无法判断");
        }
        if (gpuLengthMm > maxGpuLengthMm) {
            return new CompatResult(RULE_GPU_LENGTH, CompatLevel.BLOCK, "显卡长度超出机箱限长");
        }
        return new CompatResult(RULE_GPU_LENGTH, CompatLevel.OK, "显卡长度未超出机箱限长");
    }

    private CompatResult checkCoolerHeight(Map<Slot, Hardware> slots) {
        Hardware cooler = slots.get(Slot.COOLER);
        Hardware pcCase = slots.get(Slot.CASE);
        if (cooler == null || pcCase == null) {
            return new CompatResult(RULE_COOLER_HEIGHT, CompatLevel.WARN, "缺少散热器或机箱信息，无法判断");
        }
        Integer coolerHeightMm = readCompatInt(cooler, "heightMm");
        Integer maxCoolerHeightMm = readCompatInt(pcCase, "maxCoolerHeightMm");
        if (coolerHeightMm == null || maxCoolerHeightMm == null) {
            return new CompatResult(RULE_COOLER_HEIGHT, CompatLevel.WARN, "散热器高度或机箱限高信息无法判断");
        }
        if (coolerHeightMm <= 0 || maxCoolerHeightMm <= 0) {
            return new CompatResult(RULE_COOLER_HEIGHT, CompatLevel.WARN, "散热器高度或机箱限高信息无效，无法判断");
        }
        if (coolerHeightMm > maxCoolerHeightMm) {
            return new CompatResult(RULE_COOLER_HEIGHT, CompatLevel.BLOCK, "散热器高度超过机箱限高");
        }
        return new CompatResult(RULE_COOLER_HEIGHT, CompatLevel.OK, "散热器高度未超出机箱限高");
    }

    private CompatResult checkCoolerSocket(Map<Slot, Hardware> slots) {
        Hardware cpu = slots.get(Slot.CPU);
        Hardware cooler = slots.get(Slot.COOLER);
        if (cpu == null || cooler == null) {
            return new CompatResult(RULE_COOLER_SOCKET, CompatLevel.WARN, "缺少 CPU 或散热器信息，无法判断");
        }
        String cpuSocket = readCompatString(cpu, "socket");
        Set<String> supportedSockets = readCompatStringSet(cooler, "supportedSockets");
        if (cpuSocket == null || supportedSockets == null || supportedSockets.isEmpty()) {
            return new CompatResult(RULE_COOLER_SOCKET, CompatLevel.WARN, "CPU 插槽或散热器支持插槽信息无法判断");
        }
        if (!supportedSockets.contains(cpuSocket)) {
            return new CompatResult(RULE_COOLER_SOCKET, CompatLevel.BLOCK, "散热器不支持当前 CPU 插槽");
        }
        return new CompatResult(RULE_COOLER_SOCKET, CompatLevel.OK, "散热器支持当前 CPU 插槽");
    }

    private CompatResult checkPsuPower(Map<Slot, Hardware> slots) {
        Hardware cpu = slots.get(Slot.CPU);
        Hardware gpu = slots.get(Slot.GPU);
        Hardware psu = slots.get(Slot.PSU);
        if (cpu == null || gpu == null || psu == null) {
            return new CompatResult(RULE_PSU_POWER, CompatLevel.WARN, "缺少 CPU、显卡或电源信息，无法判断");
        }
        Integer cpuTdp = readCompatInt(cpu, "tdp");
        Integer gpuTdp = readCompatInt(gpu, "tdp");
        Integer wattage = readCompatInt(psu, "wattage");
        if (cpuTdp == null || gpuTdp == null || wattage == null) {
            return new CompatResult(RULE_PSU_POWER, CompatLevel.WARN, "CPU/GPU TDP 或电源功率信息无法判断");
        }
        if (cpuTdp <= 0 || gpuTdp <= 0 || wattage <= 0) {
            return new CompatResult(RULE_PSU_POWER, CompatLevel.WARN, "CPU/GPU TDP 或电源功率信息无效，无法判断");
        }
        long estimatedWatt = (long) cpuTdp + gpuTdp + 60;
        long requiredTwice = 3L * estimatedWatt;
        long suppliedTwice = 2L * wattage;
        if (suppliedTwice < requiredTwice) {
            return new CompatResult(RULE_PSU_POWER, CompatLevel.BLOCK, "电源功率不足以支撑整机功耗");
        }
        return new CompatResult(RULE_PSU_POWER, CompatLevel.OK, "电源功率满足整机功耗");
    }

    private CompatResult checkPsu8Pin(Map<Slot, Hardware> slots) {
        Hardware gpu = slots.get(Slot.GPU);
        Hardware psu = slots.get(Slot.PSU);
        if (gpu == null || psu == null) {
            return new CompatResult(RULE_PSU_8PIN, CompatLevel.WARN, "缺少显卡或电源信息，无法判断");
        }
        Integer required8Pin = readCompatInt(gpu, "powerConnector8pinCount");
        Integer supplied8Pin = readCompatInt(psu, "pcie8pinCount");
        if (required8Pin == null || supplied8Pin == null) {
            return new CompatResult(RULE_PSU_8PIN, CompatLevel.WARN, "显卡或电源 8pin 供电信息无法判断");
        }
        if (required8Pin < 0 || supplied8Pin < 0) {
            return new CompatResult(RULE_PSU_8PIN, CompatLevel.WARN, "显卡或电源 8pin 供电信息无效，无法判断");
        }
        if (required8Pin == 0) {
            return new CompatResult(RULE_PSU_8PIN, CompatLevel.OK, "显卡不需要外接 8pin 供电");
        }
        if (supplied8Pin < required8Pin) {
            return new CompatResult(RULE_PSU_8PIN, CompatLevel.WARN, "电源 8pin 供电接口数量不足");
        }
        return new CompatResult(RULE_PSU_8PIN, CompatLevel.OK, "电源 8pin 供电接口数量充足");
    }

    private CompatResult checkMonitorPerformance(Map<Slot, Hardware> slots) {
        Hardware monitor = slots.get(Slot.MONITOR);
        if (monitor == null) {
            return new CompatResult(RULE_MONITOR_PERFORMANCE, CompatLevel.WARN, "未选择显示器，FR-CP-09 不触发");
        }
        Hardware gpu = slots.get(Slot.GPU);
        if (gpu == null) {
            return new CompatResult(RULE_MONITOR_PERFORMANCE, CompatLevel.WARN, "缺少显卡信息，无法判断");
        }
        String resolution = readCompatString(monitor, "resolution");
        if (resolution == null
                || !(resolution.equals("1080P") || resolution.equals("2K") || resolution.equals("4K"))) {
            return new CompatResult(RULE_MONITOR_PERFORMANCE, CompatLevel.WARN, "显示器分辨率信息无法判断");
        }
        Integer perfScore = gpu.getPerfScore();
        if (perfScore == null || perfScore < 0 || perfScore > 100) {
            return new CompatResult(RULE_MONITOR_PERFORMANCE, CompatLevel.WARN, "显卡性能分信息无效，无法判断");
        }
        if (resolution.equals("1080P")) {
            return new CompatResult(RULE_MONITOR_PERFORMANCE, CompatLevel.OK, "1080P 分辨率不触发性能瓶颈提醒");
        }
        int minScore = resolution.equals("2K") ? MIN_SCORE_2K : MIN_SCORE_4K;
        if (perfScore < minScore) {
            return new CompatResult(RULE_MONITOR_PERFORMANCE, CompatLevel.WARN, "显示器分辨率可能对显卡造成瓶颈");
        }
        return new CompatResult(RULE_MONITOR_PERFORMANCE, CompatLevel.OK,
                "显卡性能满足 " + resolution + " 分辨率");
    }

    private CompatResult checkDualChannel(Map<Slot, Hardware> slots, Map<Slot, Integer> quantities) {
        Hardware ram = slots.get(Slot.RAM);
        if (ram == null) {
            return new CompatResult(RULE_DUAL_CHANNEL, CompatLevel.WARN, "未选择内存，FR-CP-10 不触发");
        }
        Integer qty = quantities == null ? null : quantities.get(Slot.RAM);
        int ramCount = qty == null ? 1 : qty;
        if (ramCount <= 0) {
            return new CompatResult(RULE_DUAL_CHANNEL, CompatLevel.WARN, "内存条数信息无效，无法判断");
        }
        if (ramCount == 1) {
            return new CompatResult(RULE_DUAL_CHANNEL, CompatLevel.WARN, "建议使用两条内存组建双通道");
        }
        return new CompatResult(RULE_DUAL_CHANNEL, CompatLevel.OK, "已使用两条及以上内存，已组成双通道");
    }

    private CompatResult checkM2Slots(Map<Slot, Hardware> slots, Map<Slot, Integer> quantities) {
        Hardware motherboard = slots.get(Slot.MOTHERBOARD);
        if (motherboard == null) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.WARN, "缺少主板信息，无法判断");
        }
        Hardware ssd = slots.get(Slot.SSD);
        if (ssd == null) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.WARN, "未选择固态，FR-CP-11 不触发");
        }
        Integer m2Slots = readCompatInt(motherboard, "m2Slots");
        if (m2Slots == null) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.WARN, "主板 M.2 接口数量信息无法判断");
        }
        if (m2Slots < 0) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.WARN, "主板 M.2 接口数量信息无效，无法判断");
        }
        String ssdInterface = readCompatString(ssd, "interface");
        if (ssdInterface == null) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.WARN, "固态接口信息无法判断");
        }
        if (!ssdInterface.equals("M2") && !ssdInterface.equals("SATA")) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.WARN, "固态接口信息无效，无法判断");
        }
        if (ssdInterface.equals("SATA")) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.OK, "固态为 SATA 接口，不占用 M.2 接口");
        }
        Integer qty = quantities == null ? null : quantities.get(Slot.SSD);
        int m2SsdCount = qty == null ? 1 : qty;
        if (m2SsdCount <= 0) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.WARN, "固态数量信息无效，无法判断");
        }
        if (m2Slots < m2SsdCount) {
            return new CompatResult(RULE_M2_SLOTS, CompatLevel.WARN, "主板 M.2 接口数量少于固态数量");
        }
        return new CompatResult(RULE_M2_SLOTS, CompatLevel.OK, "主板 M.2 接口数量充足");
    }

    private Integer readCompatInt(Hardware hardware, String key) {
        String compatTags = hardware.getCompatTags();
        if (compatTags == null || compatTags.isBlank()) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(compatTags);
            if (node == null || !node.isObject()) {
                return null;
            }
            JsonNode valueNode = node.get(key);
            if (valueNode == null || !valueNode.isIntegralNumber() || !valueNode.canConvertToInt()) {
                return null;
            }
            return valueNode.intValue();
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private String readCompatString(Hardware hardware, String key) {
        String compatTags = hardware.getCompatTags();
        if (compatTags == null || compatTags.isBlank()) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(compatTags);
            if (node == null || !node.isObject()) {
                return null;
            }
            JsonNode valueNode = node.get(key);
            if (valueNode == null || valueNode.isNull()) {
                return null;
            }
            String value = valueNode.asText().trim();
            return value.isEmpty() ? null : value;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private Set<String> readCompatStringSet(Hardware hardware, String key) {
        String compatTags = hardware.getCompatTags();
        if (compatTags == null || compatTags.isBlank()) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(compatTags);
            if (node == null || !node.isObject()) {
                return null;
            }
            JsonNode arrayNode = node.get(key);
            if (arrayNode == null || !arrayNode.isArray() || arrayNode.isEmpty()) {
                return null;
            }
            Set<String> values = new LinkedHashSet<>();
            for (JsonNode valueNode : arrayNode) {
                if (valueNode.isNull()) {
                    return null;
                }
                String value = valueNode.asText().trim();
                if (value.isEmpty()) {
                    return null;
                }
                values.add(value);
            }
            return values.isEmpty() ? null : values;
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
