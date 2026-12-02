package com.zjguide.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 硬件别名。alias_norm 唯一，搜索统一走归一化后的值。
 */
@TableName("hardware_alias")
public class HardwareAlias {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long hardwareId;
    private String alias;
    /** 去空格、小写、连字符归一后的检索键 */
    private String aliasNorm;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getHardwareId() { return hardwareId; }
    public void setHardwareId(Long hardwareId) { this.hardwareId = hardwareId; }
    public String getAlias() { return alias; }
    public void setAlias(String alias) { this.alias = alias; }
    public String getAliasNorm() { return aliasNorm; }
    public void setAliasNorm(String aliasNorm) { this.aliasNorm = aliasNorm; }
}
