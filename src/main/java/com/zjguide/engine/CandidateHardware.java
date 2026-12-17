package com.zjguide.engine;

import com.zjguide.service.price.PriceStatus;

import java.math.BigDecimal;

/**
 * R01 输出的单个候选硬件。
 *
 * @param hardwareId   硬件 ID
 * @param slot         目标槽位
 * @param brand        品牌
 * @param model        型号
 * @param price        当前可用最低价，来自 P02 统一计价
 * @param priceStatus  价格状态，REFERENCE_PRICE 必须原样保留给前端提示
 * @param perfScore    类目内相对性能分，禁止跨类目比较
 * @param brandMatched 是否命中品牌偏好
 */
public record CandidateHardware(
        Long hardwareId,
        Slot slot,
        String brand,
        String model,
        BigDecimal price,
        PriceStatus priceStatus,
        Integer perfScore,
        boolean brandMatched) {
}
