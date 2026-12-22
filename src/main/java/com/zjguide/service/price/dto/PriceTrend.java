package com.zjguide.service.price.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 型号历史价格趋势（P05，FR-HW-07）。
 *
 * <p>只反映 {@code price} 表里的采集快照，不用参考价补点；时间窗内没有快照时
 * {@code hasData=false}、量程为 null、序列为空数组，由页面显示空态。</p>
 *
 * @param hardwareId 硬件 ID
 * @param days       时间窗天数，缺省 30，取值 1–365
 * @param hasData    时间窗内是否有任何快照
 * @param minPrice   全体点的最低价，用于共享纵轴；无快照时为 null
 * @param maxPrice   全体点的最高价，用于共享纵轴；无快照时为 null
 * @param startAt    最早一次采集时间，用于共享横轴；无快照时为 null
 * @param endAt      最近一次采集时间，用于共享横轴；无快照时为 null
 * @param series     按平台分组的序列，顺序 JD → TAOBAO → PDD，只含有快照的平台
 */
public record PriceTrend(
        Long hardwareId,
        int days,
        boolean hasData,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        LocalDateTime startAt,
        LocalDateTime endAt,
        List<PlatformTrend> series) {
}
