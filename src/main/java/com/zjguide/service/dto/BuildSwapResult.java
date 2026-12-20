package com.zjguide.service.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * B06 一键改配候选结果。
 *
 * @param base    当前被替换的硬件
 * @param options 同档位候选，已按性能差、价差排序并截断
 */
public record BuildSwapResult(BaseItem base, List<SwapOption> options) {

    /**
     * @param hardwareId  硬件编号
     * @param category    槽位
     * @param brand       品牌
     * @param model       型号
     * @param perfScore   类目内性能分
     * @param price       P02 有效最低价，无价时为 null
     * @param platform    价格来源平台
     * @param priceStatus FRESH / REFERENCE_PRICE / UNAVAILABLE
     */
    public record BaseItem(Long hardwareId, String category, String brand, String model,
                           Integer perfScore, BigDecimal price, String platform, String priceStatus) {
    }

    /**
     * @param perfDelta     候选性能分 - 基准性能分，同类目内可直接相减
     * @param perfDeltaText 可读性能差文案
     * @param priceDelta    候选有效最低价 - 基准有效最低价；任一侧无价时为 null
     * @param priceDeltaText 可读价差文案
     * @param totalPrice    替换后的完整方案总价，复用 B02 试算口径
     * @param complete      替换后是否全部槽位有可用报价
     * @param hasBlock      替换后是否存在阻断
     */
    public record SwapOption(Long hardwareId, String category, String brand, String model,
                             Integer perfScore, Integer perfDelta, String perfDeltaText,
                             BigDecimal price, String platform, String priceStatus,
                             BigDecimal priceDelta, String priceDeltaText,
                             BigDecimal totalPrice, boolean complete,
                             boolean hasBlock, int blockCount, int warnCount) {
    }
}
