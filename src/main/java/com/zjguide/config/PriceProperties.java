package com.zjguide.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 报价相关配置。
 *
 * <p>有效期默认 6 小时（FR-HW-05）。写入快照时用它计算 {@code expires_at}；
 * 读取时以行内 {@code expires_at} 为准，不再重算，避免调整配置后追溯改写历史快照。</p>
 */
@Component
@ConfigurationProperties(prefix = "zjguide.price")
public class PriceProperties {

    /** 平台报价有效期，单位小时。 */
    private int expireHours = 6;

    public int getExpireHours() {
        return expireHours;
    }

    public void setExpireHours(int expireHours) {
        this.expireHours = expireHours;
    }
}
