package com.zjguide.service.dashboard.dto;

import com.zjguide.service.ai.dto.AiCallLogStats;

import java.math.BigDecimal;
import java.util.List;

/**
 * 仪表盘汇总（FR-AD-02）。
 *
 * @param hardware       硬件数与类目分布
 * @param builds         方案数（预置单列）
 * @param ai             AI 调用统计，复用 A05 口径
 * @param tokenCostYuan  token 估算成本（元，4 位小数）
 * @param priceCoverage  价格覆盖率 0~1（4 位小数）
 * @param topParts       热门配件 Top10
 */
public record DashboardStats(
        HardwareStats hardware,
        BuildStats builds,
        AiCallLogStats ai,
        BigDecimal tokenCostYuan,
        BigDecimal priceCoverage,
        List<TopPart> topParts
) {
}
