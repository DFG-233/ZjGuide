package com.zjguide.service.price.dto;

import com.zjguide.service.price.PriceStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 单个平台的报价槽位。
 *
 * <p>平台位始终存在：没有报价时 {@code status=UNAVAILABLE}、{@code price=null}，
 * 页面据此显示「暂无报价」，不显示 0 元（FR-HW-05）。</p>
 *
 * @param platform  平台枚举：JD / TAOBAO / PDD
 * @param status    时效状态
 * @param price     该槽位可用价格；UNAVAILABLE 时为 null
 * @param shop      店铺名，降级为参考价时为 null
 * @param url       购买链接，降级为参考价时为 null
 * @param fetchedAt 最近一次采集时间；从未采集时为 null
 * @param expiresAt 该次采集的过期时间；从未采集时为 null
 * @param note      展示用说明，如「暂无报价」「报价已过期，使用参考价」
 */
public record PlatformPriceView(
        String platform,
        PriceStatus status,
        BigDecimal price,
        String shop,
        String url,
        LocalDateTime fetchedAt,
        LocalDateTime expiresAt,
        String note) {
}
