package com.zjguide.service.price.dto;

/**
 * 计价入参：一件硬件与数量。
 *
 * @param hardwareId 硬件 ID
 * @param qty        数量，为空按 1 处理
 */
public record QuoteLine(Long hardwareId, Integer qty) {
}
