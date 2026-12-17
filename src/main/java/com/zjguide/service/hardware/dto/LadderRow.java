package com.zjguide.service.hardware.dto;

import com.zjguide.service.price.PriceStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * 天梯图一行（P04）。
 *
 * @param perfScore  性能分，仅类目内可比；可能为空
 * @param tier       分档：1–4，0 表示未评分
 * @param tierLabel  档位文案
 * @param price      当前最低有效价，可能为空
 * @param platform   最低价来源平台，可能为空
 * @param priceStatus 价格口径，与列表 / 详情同源
 * @param keyParams  关键参数，缺失的键不出现
 */
public record LadderRow(
        Long id,
        String brand,
        String model,
        Integer perfScore,
        int tier,
        String tierLabel,
        BigDecimal price,
        String platform,
        PriceStatus priceStatus,
        List<LadderParam> keyParams) {
}
