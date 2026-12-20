package com.zjguide.service.dto;

import java.util.List;

/**
 * B05 平台预置方案兼容自检结果。
 *
 * @param presetCount  已检查的 PRESET 方案数量
 * @param blockedCount 存在 BLOCK 或数据非法的方案数量
 * @param blocked      阻断方案明细
 */
public record PresetSelfCheckResult(
        int presetCount,
        int blockedCount,
        List<BlockedPreset> blocked) {

    /**
     * @param buildId       预置方案编号
     * @param title         预置方案标题
     * @param blockMessages 阻断原因，含规则编号或数据错误说明
     */
    public record BlockedPreset(Long buildId, String title, List<String> blockMessages) {
    }
}
