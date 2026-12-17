package com.zjguide.service.hardware.dto;

import java.math.BigDecimal;

/**
 * 新增 / 编辑硬件的请求体（H05）。
 *
 * <p>params 与 compatTags 是 JSON 文本而非对象：后台按原文保存，服务端保存前统一解析校验，
 * 避免前端把非法 JSON 先转成对象导致校验被绕过或格式被改写。</p>
 */
public record HardwareUpsertRequest(
        String category,
        String brand,
        String model,
        String params,
        String compatTags,
        Integer perfScore,
        BigDecimal refPrice,
        Integer status) {
}
