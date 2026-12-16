package com.zjguide.domain.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * AI 配置默认标记更新（A06）。
 */
@Mapper
public interface AiConfigDefaultMapper {

    /** 将除指定 id 之外的所有配置取消默认标记。 */
    @Update("UPDATE ai_config SET is_default = 0 WHERE is_default = 1 AND id <> #{id}")
    int clearDefaultExcept(@Param("id") Long id);
}
