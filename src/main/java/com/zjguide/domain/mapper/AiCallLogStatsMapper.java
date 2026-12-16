package com.zjguide.domain.mapper;

import com.zjguide.service.ai.dto.AiCallLogStats;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

/**
 * AI 调用日志汇总统计查询（A05）。
 */
@Mapper
public interface AiCallLogStatsMapper {

    /** 汇总统计；时间参数为空表示不限制。 */
    @Select("<script>"
            + "SELECT COUNT(*) AS total, "
            + "COALESCE(SUM(CASE WHEN status = 'SUCCESS' THEN 1 ELSE 0 END), 0) AS success_count, "
            + "COALESCE(SUM(CASE WHEN status = 'FALLBACK' THEN 1 ELSE 0 END), 0) AS fallback_count, "
            + "COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed_count, "
            + "AVG(latency_ms) AS avg_latency_ms, "
            + "COALESCE(SUM(tokens), 0) AS total_tokens, "
            + "COALESCE(SUM(CASE WHEN model IS NOT NULL THEN 1 ELSE 0 END), 0) AS model_call_count "
            + "FROM ai_call_log "
            + "<where>"
            + "<if test='from != null'> AND created_at &gt;= #{from}</if>"
            + "<if test='to != null'> AND created_at &lt;= #{to}</if>"
            + "</where>"
            + "</script>")
    AiCallLogStats selectStats(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
