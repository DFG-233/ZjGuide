package com.zjguide.service.dto;

import com.zjguide.engine.CompatResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 方案详情：方案头 + 槽位明细 + 当前兼容提示。
 */
public record BuildDetail(
        Long id,
        String title,
        String source,
        Integer status,
        String shareCode,
        BigDecimal totalPrice,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<Item> items,
        List<CompatResult> compatResults) {

    public record Item(
            Long hardwareId,
            String category,
            Integer qty,
            BigDecimal unitPrice,
            String platform,
            String brand,
            String model) {
    }
}
