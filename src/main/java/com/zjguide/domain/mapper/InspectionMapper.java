package com.zjguide.domain.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 数据巡检用的只读统计查询（X03 / FR-AD-10）。
 *
 * <p>孤儿引用只做计数：五组外键关系各一条 {@code LEFT JOIN ... WHERE 主表.id IS NULL}，
 * H2 与 MySQL 语义一致。正常库有外键时结果恒为 0，这里的价值是防止外键被绕过或后续迁移漏建。</p>
 */
@Mapper
public interface InspectionMapper {

    @Select("SELECT COUNT(*) FROM price p LEFT JOIN hardware h ON p.hardware_id = h.id WHERE h.id IS NULL")
    int countOrphanPrices();

    @Select("SELECT COUNT(*) FROM hardware_alias a LEFT JOIN hardware h ON a.hardware_id = h.id "
            + "WHERE h.id IS NULL")
    int countOrphanAliases();

    @Select("SELECT COUNT(*) FROM build_item i LEFT JOIN build b ON i.build_id = b.id WHERE b.id IS NULL")
    int countOrphanBuildItems();

    @Select("SELECT COUNT(*) FROM build_item i LEFT JOIN hardware h ON i.hardware_id = h.id "
            + "WHERE h.id IS NULL")
    int countOrphanBuildItemHardware();

    @Select("SELECT COUNT(*) FROM favorite f LEFT JOIN build b ON f.build_id = b.id WHERE b.id IS NULL")
    int countOrphanFavorites();
}
