package com.zjguide.engine;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.service.price.PriceService;
import com.zjguide.service.price.PriceStatus;
import com.zjguide.service.price.dto.HardwarePriceView;
import com.zjguide.service.price.dto.QuoteItem;
import com.zjguide.service.price.dto.QuoteLine;
import com.zjguide.service.price.dto.QuoteResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一计价能力（P02）。
 *
 * <p>手工攒机、AI 推荐与预置方案自检都必须调用本类，不能另写一套价格口径。</p>
 *
 * <p>规则：报价有效期 6 小时；过期时降级使用参考价并显式标记来源；
 * 缺失平台报价不伪造，前端显示「暂无报价」。逐平台时效判定由 {@link PriceService} 完成，
 * 本类只负责「取哪一档价、怎么汇总」，避免同一口径出现两份实现。</p>
 */
@Service
public class PricingService {

    private static final int SCALE = 2;

    private final PriceService priceService;

    public PricingService(PriceService priceService) {
        this.priceService = priceService;
    }

    /**
     * 单件计价结果。
     *
     * @param unitPrice 当前用于计算的单价；无法确定时为 null，调用方不得按 0 元处理
     * @param platform  价格来源平台；无可用报价时为 null
     * @param status    价格状态：平台现价、参考价或不可用
     */
    public record PricedItem(Long hardwareId, BigDecimal unitPrice, String platform, PriceStatus status) {
    }

    /**
     * 取某型号当前用于计算的单价。
     *
     * @return 无法确定价格时返回 status = UNAVAILABLE，调用方必须显式处理，不得按 0 元计算
     */
    @Transactional(readOnly = true)
    public PricedItem priceOf(Long hardwareId) {
        return toPricedItem(priceService.viewPrices(hardwareId));
    }

    /**
     * 批量取单价，供九槽位一次算价使用；不存在的 ID 会被跳过。
     */
    @Transactional(readOnly = true)
    public List<PricedItem> priceOfBatch(Collection<Long> hardwareIds) {
        return priceService.viewPricesBatch(hardwareIds).stream()
                .map(this::toPricedItem)
                .toList();
    }

    /**
     * 按件计价并汇总总价。
     *
     * <p>三条口径：每件取当前可用最低价并标明来源；参考价计入总价但保留状态；
     * 缺价件不计入、不按 0 元计算，且令 {@code complete = false}。</p>
     *
     * @param lines 槽位明细；同一硬件出现多次时数量累加
     * @throws BusinessException 明细为空、数量非正、硬件不存在时抛出
     */
    @Transactional(readOnly = true)
    public QuoteResult quote(List<QuoteLine> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "至少传入一件硬件");
        }

        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (QuoteLine line : lines) {
            if (line == null || line.hardwareId() == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "hardwareId 不能为空");
            }
            int qty = line.qty() == null ? 1 : line.qty();
            if (qty <= 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "数量必须大于 0");
            }
            merged.merge(line.hardwareId(), qty, Integer::sum);
        }

        Map<Long, HardwarePriceView> viewById = new LinkedHashMap<>();
        for (HardwarePriceView view : priceService.viewPricesBatch(merged.keySet())) {
            viewById.put(view.hardwareId(), view);
        }

        List<QuoteItem> items = new ArrayList<>(merged.size());
        BigDecimal total = BigDecimal.ZERO;
        int unavailableCount = 0;
        int referencePriceCount = 0;

        for (Map.Entry<Long, Integer> entry : merged.entrySet()) {
            Long hardwareId = entry.getKey();
            int qty = entry.getValue();
            HardwarePriceView view = viewById.get(hardwareId);
            if (view == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在：" + hardwareId);
            }

            if (view.lowestPrice() == null) {
                unavailableCount++;
                items.add(new QuoteItem(hardwareId, view.category(), view.brand(), view.model(), qty,
                        null, null, PriceStatus.UNAVAILABLE, null, "暂无可用报价，未计入总价"));
                continue;
            }

            BigDecimal unitPrice = view.lowestPrice().setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(SCALE, RoundingMode.HALF_UP);
            total = total.add(subtotal);

            String note = null;
            if (view.lowestStatus() == PriceStatus.REFERENCE_PRICE) {
                referencePriceCount++;
                note = "参考价，价格可能已变动";
            }
            items.add(new QuoteItem(hardwareId, view.category(), view.brand(), view.model(), qty,
                    unitPrice, view.lowestPlatform(), view.lowestStatus(), subtotal, note));
        }

        return new QuoteResult(List.copyOf(items), total.setScale(SCALE, RoundingMode.HALF_UP),
                unavailableCount == 0, unavailableCount, referencePriceCount);
    }

    private PricedItem toPricedItem(HardwarePriceView view) {
        PriceStatus status = view.lowestStatus() == null ? PriceStatus.UNAVAILABLE : view.lowestStatus();
        return new PricedItem(view.hardwareId(), view.lowestPrice(), view.lowestPlatform(), status);
    }
}
