package com.zjguide.service.hardware.dto;

import com.zjguide.service.price.PriceStatus;

import java.math.BigDecimal;

/**
 * 硬件列表的一行。
 *
 * <p>价格取 P02 的有效最低价，与详情页、攒机总价同源。
 * 无可用报价时 {@code price = null}、{@code priceStatus = UNAVAILABLE}，
 * 页面显示「暂无报价」，不得按 0 元展示（FR-HW-05）。</p>
 *
 * @param id          硬件 ID
 * @param category    类目代码
 * @param brand       品牌
 * @param model       型号
 * @param perfScore   类目内相对性能分，可能为 null
 * @param price       有效最低价；无报价时为 null
 * @param platform    最低价来源平台；无报价时为 null
 * @param priceStatus 价格状态：FRESH / REFERENCE_PRICE / UNAVAILABLE
 * @param note        展示提示，如「暂无报价」「参考价，价格可能已变动」；正常现价时为 null
 */
public record HardwareListItem(
        Long id,
        String category,
        String brand,
        String model,
        Integer perfScore,
        BigDecimal price,
        String platform,
        PriceStatus priceStatus,
        String note) {
}
