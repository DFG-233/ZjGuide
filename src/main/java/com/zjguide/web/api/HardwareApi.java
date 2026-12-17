package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.hardware.HardwareQueryService;
import com.zjguide.service.hardware.dto.CategorySummary;
import com.zjguide.service.hardware.dto.HardwarePageResult;
import com.zjguide.web.form.HardwareQueryForm;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 硬件列表接口（H02）。
 *
 * <p>游客可访问：{@code /api/hardware/**} 不在登录拦截范围内。
 * 价格取自 P02 的 {@code PricingService}，与详情页、攒机总价同源。</p>
 */
@RestController
@RequestMapping("/api/hardware")
public class HardwareApi {

    private final HardwareQueryService hardwareQueryService;

    public HardwareApi(HardwareQueryService hardwareQueryService) {
        this.hardwareQueryService = hardwareQueryService;
    }

    /** 首页九类入口与在售数量。 */
    @GetMapping("/categories")
    public ApiResponse<List<CategorySummary>> categories() {
        return ApiResponse.ok(hardwareQueryService.categorySummaries());
    }

    /** 列表查询：类目、品牌、价格区间、排序、分页。 */
    @GetMapping
    public ApiResponse<HardwarePageResult> list(HardwareQueryForm form) {
        return ApiResponse.ok(hardwareQueryService.list(
                form.getCategory(),
                form.getBrands(),
                form.getMinPrice(),
                form.getMaxPrice(),
                form.getSort(),
                form.getPage(),
                form.getSize()));
    }
}
