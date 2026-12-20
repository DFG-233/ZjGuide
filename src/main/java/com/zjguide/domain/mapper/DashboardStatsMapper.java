package com.zjguide.domain.mapper;

import com.zjguide.service.dashboard.dto.TopPartRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 仪表盘统计查询（X01）。
 *
 * <p>只用可移植 SQL（相关子查询、JOIN、GROUP BY、LIMIT），MySQL 与 H2 共用。</p>
 */
@Mapper
public interface DashboardStatsMapper {

    /** 在售硬件中有有效价格（未过期快照或参考价）的数量。 */
    @Select("SELECT COUNT(*) FROM hardware h WHERE h.status = 1 AND (h.ref_price IS NOT NULL "
            + "OR EXISTS (SELECT 1 FROM price p WHERE p.hardware_id = h.id AND p.expires_at > #{now}))")
    long countPriceCovered(@Param("now") LocalDateTime now);

    /** 热门配件 Top10：只统计用户方案（排除 PRESET 预置内容），按被使用数量降序。 */
    @Select("SELECT bi.hardware_id AS hardwareId, h.category AS category, h.brand AS brand, "
            + "h.model AS model, SUM(bi.qty) AS usedCount "
            + "FROM build_item bi JOIN hardware h ON h.id = bi.hardware_id "
            + "JOIN build b ON b.id = bi.build_id "
            + "WHERE b.source <> 'PRESET' "
            + "GROUP BY bi.hardware_id, h.category, h.brand, h.model "
            + "ORDER BY SUM(bi.qty) DESC, bi.hardware_id ASC LIMIT 10")
    List<TopPartRow> selectTopParts();
}
