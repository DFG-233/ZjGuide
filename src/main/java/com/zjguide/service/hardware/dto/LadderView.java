package com.zjguide.service.hardware.dto;

import java.util.List;

/**
 * 类目天梯图（P04，FR-LD-01）：类目信息 + 按性能分降序的行。
 */
public record LadderView(String category, String categoryLabel, List<LadderRow> rows) {
}
