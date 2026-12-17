package com.zjguide.service.hardware.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 后台硬件视图（H05）：在列表页展示固定列，并原样带出 params / compatTags 供编辑回填。
 *
 * @param params     参数 JSON 原文，可能为 null
 * @param compatTags 兼容标签 JSON 原文
 */
public record HardwareAdminView(
        Long id,
        String category,
        String categoryLabel,
        String brand,
        String model,
        String params,
        String compatTags,
        Integer perfScore,
        BigDecimal refPrice,
        Integer status,
        LocalDateTime updatedAt) {
}
