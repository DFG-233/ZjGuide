package com.zjguide.domain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zjguide.domain.entity.Favorite;
import org.apache.ibatis.annotations.Mapper;

/**
 * Favorite 数据访问。
 */
@Mapper
public interface FavoriteMapper extends BaseMapper<Favorite> {
}
