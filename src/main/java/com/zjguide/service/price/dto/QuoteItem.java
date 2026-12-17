package com.zjguide.service.price.dto;

import com.zjguide.service.price.PriceStatus;

import java.math.BigDecimal;

/**
 * 计价结果中的一行。
 *
 * <p>{@code unitPrice} 取该件当前可用的最低价，{@code platform} 与 {@code status} 如实标明来源：
 * 参考价（{@code REFERENCE_PRICE}）必须能被前端识别并提示，不能当作平台现价展示（FR-BD-03、FR-HW-05）。</p>
 *
 * @param hardwareId 硬件 ID
 * @param category   九个槽位类目之一
 * @param brand      品牌
 * @param model      型号
 * @param qty        数量
 * @param unitPrice  单价；无可用报价时为 null，不按 0 计算
 * @param platform   价格来源平台；无可用报价时为 null
 * @param status     价格状态（FRESH / REFERENCE_PRICE / UNAVAILABLE）
 * @param subtotal   小计 = 单价 × 数量；无可用报价时为 null
 * @param note       提示文案，如「参考价，价格可能已变动」
 */
public record QuoteItem(
        Long hardwareId,
        String category,
        String brand,
        String model,
        int qty,
        BigDecimal unitPrice,
        String platform,
        PriceStatus status,
        BigDecimal subtotal,
        String note) {
}
