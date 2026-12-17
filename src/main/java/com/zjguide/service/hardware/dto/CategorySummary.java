package com.zjguide.service.hardware.dto;

/**
 * 首页类目入口。
 *
 * <p>九个类目固定全量返回，在售数为 0 时照样出现，入口不能因为没货消失（FR-HW-01）。</p>
 *
 * @param category    类目代码，如 {@code CPU}
 * @param label       中文名，如「处理器」
 * @param onSaleCount 该类目在售型号数（{@code status = 1}）
 */
public record CategorySummary(String category, String label, int onSaleCount) {
}
