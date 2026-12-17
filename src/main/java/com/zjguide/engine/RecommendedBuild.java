package com.zjguide.engine;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * R04 输出的一套推荐方案：组合 + 综合分 + 逐件模板解释。
 *
 * @param picks               逐槽位选中件（来自 R01 候选，含品牌/型号/价格/状态）
 * @param totalPrice          总价
 * @param score               综合分（FR-AI-06，0~100）
 * @param compatResults       兼容提示（无 BLOCK）
 * @param explanations        逐槽位模板解释，型号均来自事实清单
 * @param referencePriceCount 参考价件数
 */
public record RecommendedBuild(
        Map<Slot, CandidateHardware> picks,
        BigDecimal totalPrice,
        double score,
        List<CompatResult> compatResults,
        Map<Slot, String> explanations,
        int referencePriceCount) {

    public RecommendedBuild {
        EnumMap<Slot, CandidateHardware> safePicks = new EnumMap<>(Slot.class);
        safePicks.putAll(picks);
        picks = Collections.unmodifiableMap(safePicks);
        EnumMap<Slot, String> safeExplanations = new EnumMap<>(Slot.class);
        safeExplanations.putAll(explanations);
        explanations = Collections.unmodifiableMap(safeExplanations);
        compatResults = List.copyOf(compatResults);
    }
}
