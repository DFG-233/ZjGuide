package com.zjguide.service.ai.dto;

import java.time.LocalDateTime;

/**
 * AI 提示词版本只读视图（A07）。
 */
public record AiPromptView(
        Long id,
        String code,
        Integer version,
        String content,
        Integer enabled,
        LocalDateTime createdAt,
        int contentLength
) {
}
