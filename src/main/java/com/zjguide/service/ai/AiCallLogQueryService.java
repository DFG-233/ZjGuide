package com.zjguide.service.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.AiCallLog;
import com.zjguide.domain.mapper.AiCallLogMapper;
import com.zjguide.domain.mapper.AiCallLogStatsMapper;
import com.zjguide.service.ai.dto.AiCallLogPage;
import com.zjguide.service.ai.dto.AiCallLogStats;
import com.zjguide.service.ai.dto.AiCallLogView;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

/**
 * AI 调用日志查询与统计（FR-AI-09）。
 */
@Service
public class AiCallLogQueryService {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> STATUSES = Set.of("SUCCESS", "FALLBACK", "FAILED");
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private final AiCallLogMapper mapper;
    private final AiCallLogStatsMapper statsMapper;

    public AiCallLogQueryService(AiCallLogMapper mapper, AiCallLogStatsMapper statsMapper) {
        this.mapper = mapper;
        this.statsMapper = statsMapper;
    }

    /** 分页查询日志，按创建时间倒序、id 倒序。 */
    public AiCallLogPage list(long page, long size, String status, String model, String from, String to) {
        if (page < 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "page 必须大于等于 1");
        }
        long safeSize = size <= 0 ? DEFAULT_SIZE : size;
        if (safeSize > MAX_SIZE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "size 不能超过 " + MAX_SIZE);
        }
        String safeStatus = normalizeStatus(status);
        LocalDateTime fromTime = parseTime(from, "from");
        LocalDateTime toTime = parseTime(to, "to");

        LambdaQueryWrapper<AiCallLog> wrapper = new LambdaQueryWrapper<AiCallLog>()
                .eq(StringUtils.hasText(safeStatus), AiCallLog::getStatus, safeStatus)
                .eq(StringUtils.hasText(model), AiCallLog::getModel, trimOrNull(model))
                .ge(fromTime != null, AiCallLog::getCreatedAt, fromTime)
                .le(toTime != null, AiCallLog::getCreatedAt, toTime)
                .orderByDesc(AiCallLog::getCreatedAt)
                .orderByDesc(AiCallLog::getId);
        Page<AiCallLog> result = mapper.selectPage(new Page<>(page, safeSize), wrapper);
        List<AiCallLogView> records = result.getRecords().stream().map(this::toView).toList();
        return new AiCallLogPage(records, result.getTotal(), page, safeSize);
    }

    /** 汇总统计：调用量、状态分布、成功率、平均延迟、token 合计、模型调用数。 */
    public AiCallLogStats stats(String from, String to) {
        LocalDateTime fromTime = parseTime(from, "from");
        LocalDateTime toTime = parseTime(to, "to");
        AiCallLogStats stats = statsMapper.selectStats(fromTime, toTime);
        if (stats == null) {
            stats = new AiCallLogStats();
        }
        long total = stats.getTotal() == null ? 0L : stats.getTotal();
        long success = stats.getSuccessCount() == null ? 0L : stats.getSuccessCount();
        stats.setTotal(total);
        stats.setSuccessCount(success);
        stats.setFallbackCount(stats.getFallbackCount() == null ? 0L : stats.getFallbackCount());
        stats.setFailedCount(stats.getFailedCount() == null ? 0L : stats.getFailedCount());
        stats.setTotalTokens(stats.getTotalTokens() == null ? 0L : stats.getTotalTokens());
        stats.setModelCallCount(stats.getModelCallCount() == null ? 0L : stats.getModelCallCount());
        stats.setSuccessRate(total == 0 ? 0.0 : round(success / (double) total, 4));
        stats.setAvgLatencyMs(stats.getAvgLatencyMs() == null ? null : round(stats.getAvgLatencyMs(), 1));
        return stats;
    }

    private String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String upper = status.trim().toUpperCase();
        if (!STATUSES.contains(upper)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "status 只能是 SUCCESS、FALLBACK 或 FAILED");
        }
        return upper;
    }

    private LocalDateTime parseTime(String value, String name) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim(), FORMAT);
        } catch (DateTimeParseException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    name + " 时间格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private double round(double value, int scale) {
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private AiCallLogView toView(AiCallLog log) {
        return new AiCallLogView(log.getId(), log.getUserId(), log.getRequestText(),
                log.getParsedJson(), log.getModel(), log.getTokens(), log.getLatencyMs(),
                log.getStatus(), log.getErrorMessage(), log.getCreatedAt());
    }
}
