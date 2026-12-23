package com.zjguide.service.price.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 趋势上的一个历史报价点（P05）。
 *
 * @param fetchedAt 采集时间（平台内升序）
 * @param price     采集到的价格，原样来自 {@code price} 表，不做补点
 * @param x         横轴百分比 0–100，按全体点的共享时间轴换算
 * @param y         纵轴百分比 0–100，按全体点的共享价格轴换算（价格越高越靠上）
 */
public record TrendPoint(
        LocalDateTime fetchedAt,
        BigDecimal price,
        String x,
        String y) {
}
