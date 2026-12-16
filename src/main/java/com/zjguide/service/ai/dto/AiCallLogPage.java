package com.zjguide.service.ai.dto;

import java.util.List;

/**
 * AI 调用日志分页结果。
 */
public record AiCallLogPage(List<AiCallLogView> records, long total, long page, long size) {
}
