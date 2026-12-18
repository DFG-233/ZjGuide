package com.zjguide.service.dto;

import com.zjguide.engine.CompatResult;
import com.zjguide.service.price.dto.QuoteItem;

import java.math.BigDecimal;
import java.util.List;

/**
 * 攒机实时试算结果（B02）。
 *
 * <p>与 B03 保存不同：缺价件不抛错而是标记出来，block/warn 全部随结果返回供前端展示，
 * 本结果只读、不落库。保存时才由 BuildService 按同样口径强制校验。</p>
 *
 * @param items               逐件计价明细（含单价、来源平台、状态、小计、提示）
 * @param totalPrice          总价，只累加有可用报价的件
 * @param complete            是否全部槽位都有可用报价
 * @param unavailableCount    缺价件数
 * @param referencePriceCount 使用参考价的件数
 * @param compatResults       逐条兼容结果（block/warn/ok 全量）
 * @param hasBlock            是否存在阻断项
 * @param blockCount          block 条数
 * @param warnCount           warn 条数
 */
public record BuildCheckResult(
        List<QuoteItem> items,
        BigDecimal totalPrice,
        boolean complete,
        int unavailableCount,
        int referencePriceCount,
        List<CompatResult> compatResults,
        boolean hasBlock,
        int blockCount,
        int warnCount) {
}
