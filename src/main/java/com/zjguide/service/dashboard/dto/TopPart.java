package com.zjguide.service.dashboard.dto;

/** 热门配件 Top10 的一行（X01）。 */
public record TopPart(long rank, Long hardwareId, String category, String label,
                      String brand, String model, long usedCount) {
}
