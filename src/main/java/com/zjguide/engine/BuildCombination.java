package com.zjguide.engine;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * R02 输出的一套攒机组合。
 *
 * @param picks               每个槽位选中的候选（含价格/状态/性能分）
 * @param totalPrice          各件单价之和
 * @param referencePriceCount 使用参考价的件数，供 R04/前端提示
 * @param compatResults       兼容校验结果（已剔除含 BLOCK 的组合，可能含 WARN）
 */
public record BuildCombination(
        Map<Slot, CandidateHardware> picks,
        BigDecimal totalPrice,
        int referencePriceCount,
        List<CompatResult> compatResults) {

    public BuildCombination {
        EnumMap<Slot, CandidateHardware> safePicks = new EnumMap<>(Slot.class);
        safePicks.putAll(picks);
        picks = Collections.unmodifiableMap(safePicks);
        compatResults = List.copyOf(compatResults);
    }

    /** 便于 R04 按槽位读取选中硬件。 */
    public CandidateHardware pick(Slot slot) {
        return picks.get(slot);
    }
}
