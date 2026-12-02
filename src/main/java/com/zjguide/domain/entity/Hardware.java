package com.zjguide.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 硬件型号主表。9 个类目共用此表，差异参数放 params JSON。
 */
@TableName("hardware")
public class Hardware {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** CPU/GPU/MOTHERBOARD/RAM/SSD/PSU/CASE/COOLER/MONITOR */
    private String category;
    private String brand;
    private String model;
    /** 类目差异化参数，JSON 字符串 */
    private String params;
    /** 兼容判断所需结构化属性，JSON 字符串 */
    private String compatTags;
    /** 类目内相对性能分，禁止跨类目比较 */
    private Integer perfScore;
    /** 参考价，仅在报价过期时降级展示 */
    private BigDecimal refPrice;
    /** 1 在售 / 0 下架 */
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getParams() { return params; }
    public void setParams(String params) { this.params = params; }
    public String getCompatTags() { return compatTags; }
    public void setCompatTags(String compatTags) { this.compatTags = compatTags; }
    public Integer getPerfScore() { return perfScore; }
    public void setPerfScore(Integer perfScore) { this.perfScore = perfScore; }
    public BigDecimal getRefPrice() { return refPrice; }
    public void setRefPrice(BigDecimal refPrice) { this.refPrice = refPrice; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
