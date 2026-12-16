package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.price.PriceService;
import com.zjguide.service.price.dto.HardwarePriceView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 硬件报价查询接口（P01）。
 *
 * <p>游客可访问：未被 {@code LoginInterceptor} 拦截，本身也不调用 {@code requireLogin}。
 * H02 列表、H04 详情与丙 B02 实时总价共用这一个入口，避免各写一套取价口径。</p>
 */
@RestController
@RequestMapping("/api/hardware")
public class PriceApi {

    private final PriceService priceService;

    public PriceApi(PriceService priceService) {
        this.priceService = priceService;
    }

    @GetMapping("/{id}/prices")
    public ApiResponse<HardwarePriceView> prices(@PathVariable Long id) {
        return ApiResponse.ok(priceService.viewPrices(id));
    }
}
