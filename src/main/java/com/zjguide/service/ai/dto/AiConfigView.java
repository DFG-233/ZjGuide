package com.zjguide.service.ai.dto;

import java.math.BigDecimal;

/**
 * AI 供应商配置只读视图（脱敏）。不含密文与明文密钥。
 */
public record AiConfigView(
        Long id,
        String providerName,
        String baseUrl,
        String model,
        String maskedKey,
        boolean keyUsable,
        BigDecimal temperature,
        Integer timeoutSeconds,
        Integer isDefault
) {
}
