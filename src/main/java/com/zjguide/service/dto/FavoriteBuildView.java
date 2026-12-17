package com.zjguide.service.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 我的收藏列表项（U05）。
 *
 * @param accessible 方案当前是否仍可查看（公开或本人，且未下架）
 */
public record FavoriteBuildView(
        Long buildId,
        String title,
        String source,
        Integer status,
        BigDecimal totalPrice,
        String shareCode,
        LocalDateTime favoritedAt,
        LocalDateTime updatedAt,
        boolean accessible
) {
}
