package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.price.HardwarePriceTrendService;
import com.zjguide.service.price.PriceService;
import com.zjguide.service.price.dto.HardwarePriceView;
import com.zjguide.service.price.dto.PriceTrend;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 硬件报价查询接口（P01）与历史价格趋势接口（P05）。
 *
 * <p>游客可访问：未被 {@code LoginInterceptor} 拦截，本身也不调用 {@code requireLogin}。
 * H02 列表、H04 详情与丙 B02 实时总价共用这一个入口，避免各写一套取价口径。</p>
 */
@RestController
@RequestMapping("/api/hardware")
public class PriceApi {

    private final PriceService priceService;
    private final HardwarePriceTrendService trendService;

    public PriceApi(PriceService priceService, HardwarePriceTrendService trendService) {
        this.priceService = priceService;
        this.trendService = trendService;
    }

    @GetMapping("/{id}/prices")
    public ApiResponse<HardwarePriceView> prices(@PathVariable Long id) {
        return ApiResponse.ok(priceService.viewPrices(id));
    }

    /**
     * 历史价格趋势（FR-HW-07）：只统计时间窗内的采集快照，按平台分组。
     * 无快照时返回 {@code hasData=false}，不用参考价补点。
     */
    @GetMapping("/{id}/price-history")
    public ApiResponse<PriceTrend> priceHistory(
            @PathVariable Long id,
            @RequestParam(value = "days", required = false) String days) {
        return ApiResponse.ok(trendService.trend(id, HardwarePriceTrendService.parseDays(days)));
    }

    /**
     * 批量取价：攒机九槽位一次算价，避免逐件请求。
     * 入参为逗号分隔的硬件 ID；不存在的 ID 会被跳过。
     */
    @GetMapping("/prices")
    public ApiResponse<List<HardwarePriceView>> batchPrices(
            @RequestParam(value = "ids", required = false) List<Long> ids) {
        return ApiResponse.ok(priceService.viewPricesBatch(ids));
    }
}
