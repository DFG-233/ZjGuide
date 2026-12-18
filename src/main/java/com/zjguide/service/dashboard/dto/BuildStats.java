package com.zjguide.service.dashboard.dto;

/** 方案统计（X01）：不含平台预置。 */
public record BuildStats(long total, long manualCount, long aiCount, long presetCount, long publicCount) {
}
