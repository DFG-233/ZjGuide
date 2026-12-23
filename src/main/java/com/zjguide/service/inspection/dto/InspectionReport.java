package com.zjguide.service.inspection.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 数据巡检报告（X03 / FR-AD-10）。
 *
 * <p>只读报告，不含任何修复动作。过期报价属常态（有效期 6 小时），只作信息展示；
 * {@code healthy} 只看孤儿引用、异常价格、阻断方案三项。</p>
 *
 * @param checkedAt                巡检时间
 * @param priceSnapshotCount       报价快照总条数
 * @param orphanTotal              五组孤儿引用计数之和
 * @param orphanRefs               逐组孤儿引用明细
 * @param expiredPrices            过期报价汇总与样本
 * @param abnormalThresholdPercent 异常价格判定阈值（偏离参考价百分比）
 * @param abnormalPriceCount       异常价格总数
 * @param abnormalPrices           异常价格明细（按偏离度降序截断）
 * @param buildsChecked            参与兼容巡检的方案数
 * @param blockedBuildCount        存在 BLOCK 或数据不合法的方案数
 * @param blockedBuilds            阻断方案明细（截断）
 * @param healthy                  无孤儿引用、无异常价格、无阻断方案
 */
public record InspectionReport(
        LocalDateTime checkedAt,
        int priceSnapshotCount,
        int orphanTotal,
        List<OrphanRef> orphanRefs,
        ExpiredPrices expiredPrices,
        int abnormalThresholdPercent,
        int abnormalPriceCount,
        List<AbnormalPrice> abnormalPrices,
        int buildsChecked,
        int blockedBuildCount,
        List<BlockedBuild> blockedBuilds,
        boolean healthy) {

    /** 一组孤儿引用：引用列 → 主表关系。 */
    public record OrphanRef(String key, String label, int count) {
    }

    /** 过期报价汇总：总数、涉及型号数、最近过期的样本。 */
    public record ExpiredPrices(int total, int hardwareCount, List<ExpiredPrice> samples) {
    }

    /** 一条过期报价样本。 */
    public record ExpiredPrice(
            Long hardwareId,
            String brand,
            String model,
            String platform,
            String platformLabel,
            BigDecimal price,
            LocalDateTime fetchedAt,
            LocalDateTime expiredAt) {
    }

    /** 一条异常价格：最新快照价与参考价偏离超过阈值。 */
    public record AbnormalPrice(
            Long hardwareId,
            String brand,
            String model,
            String platform,
            String platformLabel,
            BigDecimal price,
            BigDecimal refPrice,
            BigDecimal deviationPercent,
            LocalDateTime fetchedAt) {
    }

    /** 一套不可攒机的方案；数据不合法（下架、明细为空）也归入此类并写明原因。 */
    public record BlockedBuild(Long buildId, String title, String source, List<String> messages) {
    }
}
