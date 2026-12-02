package com.zjguide.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 平台报价快照。按快照追加，不原地覆盖历史。
 */
@TableName("price")
public class Price {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long hardwareId;
    /** JD / TAOBAO / PDD */
    private String platform;
    private BigDecimal price;
    private String shop;
    private String url;
    private LocalDateTime fetchedAt;
    /** 有效期 6 小时，过期后降级使用参考价 */
    private LocalDateTime expiresAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getHardwareId() { return hardwareId; }
    public void setHardwareId(Long hardwareId) { this.hardwareId = hardwareId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public String getShop() { return shop; }
    public void setShop(String shop) { this.shop = shop; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public LocalDateTime getFetchedAt() { return fetchedAt; }
    public void setFetchedAt(LocalDateTime fetchedAt) { this.fetchedAt = fetchedAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
}
