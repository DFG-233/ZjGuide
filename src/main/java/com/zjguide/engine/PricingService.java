package com.zjguide.engine;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * 统一计价能力。
 *
 * <p>手工攒机、AI 推荐与预置方案自检都必须调用本类，不能另写一套价格口径。</p>
 *
 * <p>规则：报价有效期 6 小时；过期时降级使用参考价并显式标记来源；
 * 缺失平台报价不伪造，前端显示「暂无报价」。当前为骨架。</p>
 */
@Service
public class PricingService {

    /** 价格来源标记，前端据此展示采集时间或参考价提示。 */
    public enum PriceSource {
        /** 平台快照且在有效期内 */
        LIVE_QUOTE,
        /** 价格过期，使用硬件参考价 */
        REFERENCE_PRICE,
        /** 无任何可用价格 */
        UNAVAILABLE
    }

    public record PricedItem(Long hardwareId, BigDecimal unitPrice, String platform, PriceSource source) {
    }

    /**
     * 取某型号当前用于计算的单价。
     *
     * @return 无法确定价格时返回 source = UNAVAILABLE，调用方必须显式处理，不得按 0 元计算
     */
    public PricedItem priceOf(Long hardwareId) {
        // TODO 乙包：查有效快照 -> 选最低价 -> 过期回退 ref_price -> 都没有则 UNAVAILABLE。
        return new PricedItem(hardwareId, null, null, PriceSource.UNAVAILABLE);
    }
}
