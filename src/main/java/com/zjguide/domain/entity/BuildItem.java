package com.zjguide.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;

/**
 * 方案中的一个槽位。同一方案同一类目只能一件。
 */
@TableName("build_item")
public class BuildItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long buildId;
    private Long hardwareId;
    /** 九个槽位类目之一 */
    private String category;
    private Integer qty;
    /** 保存时的成交单价快照 */
    private BigDecimal unitPrice;
    private String platform;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getBuildId() { return buildId; }
    public void setBuildId(Long buildId) { this.buildId = buildId; }
    public Long getHardwareId() { return hardwareId; }
    public void setHardwareId(Long hardwareId) { this.hardwareId = hardwareId; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Integer getQty() { return qty; }
    public void setQty(Integer qty) { this.qty = qty; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
}
