package com.zjguide.service.price.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 计价结果。
 *
 * @param items               逐件明细，顺序与入参一致（同件重复出现会合并数量）
 * @param totalPrice          总价，只累加有可用报价的件；全部缺价时为 0.00，须结合 {@code complete} 判断
 * @param complete            true 表示九件（或传入件）全部有可用报价
 * @param unavailableCount    缺价件数
 * @param referencePriceCount 使用参考价的件数
 */
public record QuoteResult(
        List<QuoteItem> items,
        BigDecimal totalPrice,
        boolean complete,
        int unavailableCount,
        int referencePriceCount) {
}
