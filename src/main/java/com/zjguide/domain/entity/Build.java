package com.zjguide.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 攒机方案。
 */
@TableName("build")
public class Build {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** 平台预置方案此字段为空 */
    private Long userId;
    private String title;
    /** MANUAL / AI / PRESET */
    private String source;
    private BigDecimal totalPrice;
    /** 0 草稿 / 1 公开 / 2 下架 */
    private Integer status;
    /** 唯一分享码，游客可凭此浏览 */
    private String shareCode;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static String newShareCode() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public BigDecimal getTotalPrice() { return totalPrice; }
    public void setTotalPrice(BigDecimal totalPrice) { this.totalPrice = totalPrice; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public String getShareCode() { return shareCode; }
    public void setShareCode(String shareCode) { this.shareCode = shareCode; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
