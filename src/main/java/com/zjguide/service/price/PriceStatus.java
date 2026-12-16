package com.zjguide.service.price;

/**
 * 单个平台报价的时效状态。
 *
 * <p>{@code FRESH} 与 {@code REFERENCE_PRICE} 必须区分：前者是平台实时快照，
 * 后者是快照过期后降级使用的硬件参考价。混用会让页面把参考价冒充成平台报价（FR-HW-05）。</p>
 */
public enum PriceStatus {

    /** 快照仍在有效期内。 */
    FRESH,
    /** 快照已过期，降级使用 hardware.ref_price。 */
    REFERENCE_PRICE,
    /** 无报价，或已过期且没有参考价可降级。 */
    UNAVAILABLE
}
