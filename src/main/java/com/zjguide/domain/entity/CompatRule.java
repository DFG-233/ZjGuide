package com.zjguide.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 兼容规则配置。判定逻辑在代码中，此表只放阈值、开关与文案，禁止存可执行表达式。
 */
@TableName("compat_rule")
public class CompatRule {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** 与 FR-CP-xx 对应，如 FR-CP-01 */
    private String code;
    /** BLOCK / WARN */
    private String level;
    /** 阈值等参数，JSON 字符串 */
    private String cond;
    private String messageTemplate;
    private Integer enabled;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public String getCond() { return cond; }
    public void setCond(String cond) { this.cond = cond; }
    public String getMessageTemplate() { return messageTemplate; }
    public void setMessageTemplate(String messageTemplate) { this.messageTemplate = messageTemplate; }
    public Integer getEnabled() { return enabled; }
    public void setEnabled(Integer enabled) { this.enabled = enabled; }
}
