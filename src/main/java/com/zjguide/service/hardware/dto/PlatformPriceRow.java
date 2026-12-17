package com.zjguide.service.hardware.dto;

import com.zjguide.service.price.PriceStatus;

import java.math.BigDecimal;

/**
 * 详情页单个平台的展示行。
 *
 * <p>字段语义与 P01 的 {@code PlatformPriceView} 一致，这里不重新判定时效，
 * 只补展示用的平台中文名与「X 小时前采集」文案。</p>
 *
 * @param platform      平台代码：JD / TAOBAO / PDD
 * @param platformLabel 平台中文名
 * @param status        FRESH / REFERENCE_PRICE / UNAVAILABLE
 * @param price         可用价格；无报价时为 null，页面显示「暂无报价」
 * @param shop          店铺名，降级为参考价时为 null
 * @param url           购买链接，可空
 * @param fetchedText   如「3 小时前采集」；从未采集时为 null
 * @param note          展示提示，如「报价已过期，使用参考价」
 */
public record PlatformPriceRow(
        String platform,
        String platformLabel,
        PriceStatus status,
        BigDecimal price,
        String shop,
        String url,
        String fetchedText,
        String note) {
}
