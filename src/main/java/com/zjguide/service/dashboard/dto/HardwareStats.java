package com.zjguide.service.dashboard.dto;

import java.util.List;

/** 硬件统计（X01）：在售总数与九类目分布。 */
public record HardwareStats(long totalOnSale, List<CategoryCount> categories) {
}
