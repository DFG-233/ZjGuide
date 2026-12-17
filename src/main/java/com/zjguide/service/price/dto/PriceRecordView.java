package com.zjguide.service.price.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 后台报价快照视图（P03）：在快照原字段外补一个过期标记，方便管理员判断是否需要补采。
 *
 * @param expired 是否已过期；过期后前台按 P01 口径降级使用参考价
 */
public record PriceRecordView(
        Long id,
        Long hardwareId,
        String platform,
        BigDecimal price,
        String shop,
        String url,
        LocalDateTime fetchedAt,
        LocalDateTime expiresAt,
        boolean expired) {
}
