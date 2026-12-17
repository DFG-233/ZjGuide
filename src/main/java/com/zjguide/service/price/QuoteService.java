package com.zjguide.service.price;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.service.price.dto.HardwarePriceView;
import com.zjguide.service.price.dto.QuoteItem;
import com.zjguide.service.price.dto.QuoteLine;
import com.zjguide.service.price.dto.QuoteResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一计价（P02）。
 *
 * <p>手工攒机（丙 B01/B02）与 AI 推荐（R 系列）共用同一套口径，口径来源：FR-BD-02、FR-BD-03、FR-HW-05。</p>
 *
 * <p>三条不可动摇的规则：</p>
 * <ol>
 *   <li>每件取该件当前可用的最低价，并如实返回来源平台与状态，不做「用户统一选一个平台」。</li>
 *   <li>参考价（{@code REFERENCE_PRICE}）计入总价，但状态必须保留，前端据此提示「价格可能已变动」。</li>
 *   <li>无可用报价（{@code UNAVAILABLE}）的件不计入总价，也不按 0 元计算，{@code complete} 置 false。</li>
 * </ol>
 */
@Service
public class QuoteService {

    private static final int SCALE = 2;

    private final PriceService priceService;

    public QuoteService(PriceService priceService) {
        this.priceService = priceService;
    }

    /**
     * 按件计价并汇总总价。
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
}
