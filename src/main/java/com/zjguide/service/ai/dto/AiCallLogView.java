package com.zjguide.service.ai.dto;

import java.time.LocalDateTime;

/**
 * AI 调用日志只读视图。
 */
public record AiCallLogView(
        Long id,
        Long userId,
        String requestText,
        String parsedJson,
        String model,
        Integer tokens,
        Integer latencyMs,
        String status,
        String errorMessage,
        LocalDateTime createdAt
) {
}
