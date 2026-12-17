package com.zjguide.service.hardware;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 硬件详情页字段字典（H04）。
 *
 * <p>口径来源：《ZjGuide硬件字段字典》§3 兼容字段、§4 展示字段。
 * 字典决定三件事：展示哪些键、中文名、展示顺序与单位。采集数据只存键值，不在 JSON 里塞单位。</p>
 *
 * <p>九类 `params` 互不相同，因此参数标签按类目分开；`compat_tags` 的键全局一致，用一张表。
 * 数组字段（`supportedFormFactors`、`supportedSockets`）不设单位。</p>
 */
public final class HardwareFieldDictionary {

    /** 兼容标签：键顺序即页面展示顺序。 */
    private static final Map<String, String> COMPAT_LABELS = labels(
            "socket", "插槽",
            "tdp", "热设计功耗",
            "memoryType", "内存类型",
            "formFactor", "板型",
            "m2Slots", "M.2 插槽数",
            "capacityGb", "单条容量",
            "lengthMm", "显卡长度",
            "powerConnector8pinCount", "8pin 供电",
            "interface", "接口",
            "wattage", "额定功率",
            "pcie8pinCount", "PCIe 8pin 供电",
            "supportedFormFactors", "支持板型",
            "maxGpuLengthMm", "最大显卡长度",
            "maxCoolerHeightMm", "最大散热器高度",
            "supportedSockets", "支持插槽",
            "heightMm", "散热器高度",
            "resolution", "分辨率");

    /** 展示字段：九类各自的键与中文名。 */
    private static final Map<String, Map<String, String>> PARAM_LABELS = paramLabels();

    /** 兼容必填键：字段字典 §3，后台保存前必须存在的键。 */
    private static final Map<String, List<String>> REQUIRED_COMPAT_KEYS = buildRequiredCompatKeys();

    /** 值为数组的兼容键；其余必填键按非空标量校验。 */
    private static final Set<String> ARRAY_COMPAT_KEYS = Set.of("supportedFormFactors", "supportedSockets");

    /** 单位表：同一个键在所有类目里单位一致。 */
    private static final Map<String, String> UNITS = labels(
            "cores", "核",
            "threads", "线程",
            "baseClockGhz", "GHz",
            "memorySlots", "个",
            "m2Slots", "个",
            "speedMhz", "MHz",
            "vramGb", "GB",
            "capacityGb", "GB",
            "readSpeedMb", "MB/s",
            "tdp", "W",
            "wattage", "W",
            "lengthMm", "mm",
            "maxGpuLengthMm", "mm",
            "maxCoolerHeightMm", "mm",
            "heightMm", "mm",
            "fanSizeMm", "mm",
            "noiseDb", "dB",
            "refreshHz", "Hz",
            "responseMs", "ms",
            "pcie8pinCount", "个",
            "powerConnector8pinCount", "个");

    private HardwareFieldDictionary() {
    }

    public static Map<String, String> compatLabels() {
        return COMPAT_LABELS;
    }

    /** 类目参数标签；未知类目返回空表，页面退化为只显示 JSON 里的键。 */
    public static Map<String, String> paramLabels(String category) {
        return PARAM_LABELS.getOrDefault(category, Map.of());
    }

    /** 字段单位，无单位返回 null。 */
    public static String unitOf(String key) {
        return UNITS.get(key);
    }

    /** 类目的兼容必填键；未知类目返回空表。 */
    public static List<String> requiredCompatKeys(String category) {
        return REQUIRED_COMPAT_KEYS.getOrDefault(category, List.of());
    }

    /** 该兼容键是否为数组类型。 */
    public static boolean isArrayCompatKey(String key) {
        return ARRAY_COMPAT_KEYS.contains(key);
    }

    private static Map<String, Map<String, String>> paramLabels() {
        Map<String, Map<String, String>> byCategory = new LinkedHashMap<>();
        byCategory.put("CPU", labels(
                "cores", "核心数",
                "threads", "线程数",
                "baseClockGhz", "基础频率"));
        byCategory.put("MOTHERBOARD", labels(
                "chipset", "芯片组",
                "memorySlots", "内存插槽数"));
        byCategory.put("RAM", labels(
                "speedMhz", "内存频率",
                "kitDetail", "套装说明"));
        byCategory.put("GPU", labels(
                "vramGb", "显存容量",
                "gpuChip", "核心型号"));
        byCategory.put("SSD", labels(
                "capacityGb", "容量",
                "readSpeedMb", "读取速度"));
        byCategory.put("PSU", labels(
                "efficiency", "80Plus 等级",
                "modular", "模组类型"));
        byCategory.put("CASE", labels(
                "color", "颜色",
                "sidePanel", "侧板类型"));
        byCategory.put("COOLER", labels(
                "fanSizeMm", "风扇尺寸",
                "noiseDb", "噪音"));
        byCategory.put("MONITOR", labels(
                "panel", "面板类型",
                "refreshHz", "刷新率",
                "responseMs", "响应时间"));
        return Collections.unmodifiableMap(byCategory);
    }

    private static Map<String, List<String>> buildRequiredCompatKeys() {
        Map<String, List<String>> byCategory = new LinkedHashMap<>();
        byCategory.put("CPU", List.of("socket", "tdp"));
        byCategory.put("MOTHERBOARD", List.of("socket", "memoryType", "formFactor", "m2Slots"));
        byCategory.put("RAM", List.of("memoryType", "capacityGb"));
        byCategory.put("GPU", List.of("lengthMm", "tdp", "powerConnector8pinCount"));
        byCategory.put("SSD", List.of("interface"));
        byCategory.put("PSU", List.of("wattage", "pcie8pinCount"));
        byCategory.put("CASE", List.of("supportedFormFactors", "maxGpuLengthMm", "maxCoolerHeightMm"));
        byCategory.put("COOLER", List.of("supportedSockets", "heightMm"));
        byCategory.put("MONITOR", List.of("resolution"));
        return Collections.unmodifiableMap(byCategory);
    }

    private static Map<String, String> labels(String... pairs) {
        if (pairs.length % 2 != 0) {
            throw new IllegalArgumentException("字段字典必须成对配置键与中文名");
        }
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return Collections.unmodifiableMap(map);
    }
}
