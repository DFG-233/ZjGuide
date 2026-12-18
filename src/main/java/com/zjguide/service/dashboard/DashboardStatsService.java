package com.zjguide.service.dashboard;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.DashboardStatsMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.ai.AiCallLogQueryService;
import com.zjguide.service.ai.dto.AiCallLogStats;
import com.zjguide.service.dashboard.dto.BuildStats;
import com.zjguide.service.dashboard.dto.CategoryCount;
import com.zjguide.service.dashboard.dto.DashboardStats;
import com.zjguide.service.dashboard.dto.HardwareStats;
import com.zjguide.service.dashboard.dto.TopPart;
import com.zjguide.service.dashboard.dto.TopPartRow;
import com.zjguide.service.hardware.HardwareCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 仪表盘聚合统计（X01 / FR-AD-02）。
 *
 * <p>七块指标：硬件数、方案数、AI 调用量与成功率、平均延迟、token 估算成本、
 * 价格覆盖率、热门配件 Top10。AI 部分直接复用 A05 的口径，不重复写 SQL。</p>
 */
@Service
public class DashboardStatsService {

    private static final Logger log = LoggerFactory.getLogger(DashboardStatsService.class);
    private static final int STATUS_ON_SALE = 1;
    private static final int STATUS_PUBLIC = 1;
    private static final BigDecimal MILLION = new BigDecimal("1000000");

    private final HardwareMapper hardwareMapper;
    private final BuildMapper buildMapper;
    private final DashboardStatsMapper statsMapper;
    private final AiCallLogQueryService aiCallLogQueryService;
    private final BigDecimal tokenPricePerMillion;

    public DashboardStatsService(HardwareMapper hardwareMapper,
                                 BuildMapper buildMapper,
                                 DashboardStatsMapper statsMapper,
                                 AiCallLogQueryService aiCallLogQueryService,
                                 @Value("${zjguide.dashboard.token-price-per-million:2.0}") BigDecimal tokenPricePerMillion) {
        this.hardwareMapper = hardwareMapper;
        this.buildMapper = buildMapper;
        this.statsMapper = statsMapper;
        this.aiCallLogQueryService = aiCallLogQueryService;
        this.tokenPricePerMillion = tokenPricePerMillion == null ? new BigDecimal("2.0") : tokenPricePerMillion;
    }

    /** 聚合全部指标；单块失败只影响该块（返回 0/空），不整页报错。 */
    @Transactional(readOnly = true)
    public DashboardStats load() {
        HardwareStats hardware = loadHardware();
        BuildStats builds = loadBuilds();
        AiCallLogStats ai = safeAiStats();

        long tokens = ai.getTotalTokens() == null ? 0L : ai.getTotalTokens();
        BigDecimal tokenCost = BigDecimal.valueOf(tokens).multiply(tokenPricePerMillion)
                .divide(MILLION, 4, RoundingMode.HALF_UP);

        BigDecimal coverage = priceCoverage(hardware.totalOnSale());
        List<TopPart> topParts = loadTopParts();
        return new DashboardStats(hardware, builds, ai, tokenCost, coverage, topParts);
    }

    private HardwareStats loadHardware() {
        List<Hardware> rows;
        try {
            rows = hardwareMapper.selectList(new LambdaQueryWrapper<Hardware>()
                    .select(Hardware::getCategory)
                    .eq(Hardware::getStatus, STATUS_ON_SALE));
        } catch (RuntimeException ex) {
            log.warn("仪表盘硬件统计失败：{}", ex.getClass().getSimpleName());
            rows = List.of();
        }
        Map<String, Long> countByCategory = new HashMap<>();
        for (Hardware row : rows) {
            String category = row.getCategory();
            if (category != null) {
                countByCategory.merge(category, 1L, Long::sum);
            }
        }
        List<CategoryCount> categories = new ArrayList<>(HardwareCategory.values().length);
        for (HardwareCategory category : HardwareCategory.values()) {
            categories.add(new CategoryCount(category.code(), category.label(),
                    countByCategory.getOrDefault(category.code(), 0L)));
        }
        return new HardwareStats(rows.size(), List.copyOf(categories));
    }

    private BuildStats loadBuilds() {
        try {
            long preset = countBuilds(new LambdaQueryWrapper<Build>().eq(Build::getSource, "PRESET"));
            long manual = countBuilds(new LambdaQueryWrapper<Build>().eq(Build::getSource, "MANUAL"));
            long ai = countBuilds(new LambdaQueryWrapper<Build>().eq(Build::getSource, "AI"));
            long publicCount = countBuilds(new LambdaQueryWrapper<Build>().eq(Build::getStatus, STATUS_PUBLIC));
            long total = countBuilds(new LambdaQueryWrapper<Build>().ne(Build::getSource, "PRESET"));
            return new BuildStats(total, manual, ai, preset, publicCount);
        } catch (RuntimeException ex) {
            log.warn("仪表盘方案统计失败：{}", ex.getClass().getSimpleName());
            return new BuildStats(0, 0, 0, 0, 0);
        }
    }

    private long countBuilds(LambdaQueryWrapper<Build> wrapper) {
        Long count = buildMapper.selectCount(wrapper);
        return count == null ? 0L : count;
    }

    private AiCallLogStats safeAiStats() {
        try {
            AiCallLogStats stats = aiCallLogQueryService.stats(null, null);
            return stats == null ? new AiCallLogStats() : stats;
        } catch (RuntimeException ex) {
            log.warn("仪表盘 AI 统计失败：{}", ex.getClass().getSimpleName());
            return new AiCallLogStats();
        }
    }

    private BigDecimal priceCoverage(long totalOnSale) {
        if (totalOnSale <= 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        long covered;
        try {
            covered = statsMapper.countPriceCovered(LocalDateTime.now());
        } catch (RuntimeException ex) {
            log.warn("仪表盘价格覆盖统计失败：{}", ex.getClass().getSimpleName());
            covered = 0L;
        }
        return BigDecimal.valueOf(covered)
                .divide(BigDecimal.valueOf(totalOnSale), 4, RoundingMode.HALF_UP);
    }

    private List<TopPart> loadTopParts() {
        List<TopPartRow> rows;
        try {
            rows = statsMapper.selectTopParts();
        } catch (RuntimeException ex) {
            log.warn("仪表盘热门配件统计失败：{}", ex.getClass().getSimpleName());
            return List.of();
        }
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<TopPart> result = new ArrayList<>(rows.size());
        long rank = 1;
        for (TopPartRow row : rows) {
            String category = row.getCategory();
            String label = HardwareCategory.of(category)
                    .map(HardwareCategory::label).orElse(Objects.toString(category, ""));
            result.add(new TopPart(rank++, row.getHardwareId(), category, label,
                    row.getBrand(), row.getModel(), row.getUsedCount() == null ? 0L : row.getUsedCount()));
        }
        return List.copyOf(result);
    }
}
