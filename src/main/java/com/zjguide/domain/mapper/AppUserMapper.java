package com.zjguide.domain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zjguide.domain.entity.AppUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * AppUser 数据访问。
 */
@Mapper
public interface AppUserMapper extends BaseMapper<AppUser> {
}
