package com.zjguide.service.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 我的配置列表视图，不携带大明细。
 */
public record BuildSummary(
        Long id,
        String title,
        String source,
        Integer status,
        BigDecimal totalPrice,
        String shareCode,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
