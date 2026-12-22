package com.zjguide.service.price.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 单个平台的历史价格序列（P05）。
 *
 * @param platform     平台代码：JD / TAOBAO / PDD
 * @param platformLabel 平台中文名
 * @param color        折线颜色，仅用于图例与线条，不代表平台品牌色
 * @param pointCount   快照条数；只有 1 条时曲线无法反映波动
 * @param latestPrice  最近一次采集价
 * @param lowestPrice  本平台时间窗内最低采集价
 * @param highestPrice 本平台时间窗内最高采集价
 * @param polyline     SVG {@code polyline} 的 points 值；单点快照输出两端等高的水平线
 * @param points       明细点，按采集时间升序
 */
public record PlatformTrend(
        String platform,
        String platformLabel,
        String color,
        int pointCount,
        BigDecimal latestPrice,
        BigDecimal lowestPrice,
        BigDecimal highestPrice,
        String polyline,
        List<TrendPoint> points) {
}
