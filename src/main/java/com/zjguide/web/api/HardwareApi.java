package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.hardware.HardwareDetailService;
import com.zjguide.service.hardware.HardwareQueryService;
import com.zjguide.service.hardware.dto.CategorySummary;
import com.zjguide.service.hardware.dto.HardwareDetail;
import com.zjguide.service.hardware.dto.HardwarePageResult;
import com.zjguide.web.form.HardwareQueryForm;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 硬件库接口：列表（H02）与详情（H04）。
 *
 * <p>游客可访问：{@code /api/hardware/**} 不在登录拦截范围内。
 * 价格取自 P02 的 {@code PricingService} / P01 的 {@code PriceService}，与攒机总价同源。</p>
 */
@RestController
@RequestMapping("/api/hardware")
public class HardwareApi {

    private final HardwareQueryService hardwareQueryService;
    private final HardwareDetailService hardwareDetailService;

    public HardwareApi(HardwareQueryService hardwareQueryService,
                       HardwareDetailService hardwareDetailService) {
        this.hardwareQueryService = hardwareQueryService;
        this.hardwareDetailService = hardwareDetailService;
    }

    /** 首页九类入口与在售数量。 */
    @GetMapping("/categories")
    public ApiResponse<List<CategorySummary>> categories() {
        return ApiResponse.ok(hardwareQueryService.categorySummaries());
    }

    /** 列表查询：类目、品牌、价格区间、关键字、排序、分页。 */
    @GetMapping
    public ApiResponse<HardwarePageResult> list(HardwareQueryForm form) {
        return ApiResponse.ok(hardwareQueryService.list(
                form.getCategory(),
                form.getBrands(),
                form.getMinPrice(),
                form.getMaxPrice(),
                form.getKeyword(),
                form.getSort(),
                form.getPage(),
                form.getSize()));
    }

    /**
     * 详情：参数表、兼容标签、三平台报价。
     * 不存在的型号返回 404；下架型号照常返回，由调用方看 {@code status}。
     */
    @GetMapping("/{id}")
    public ApiResponse<HardwareDetail> detail(@PathVariable Long id) {
        return ApiResponse.ok(hardwareDetailService.detail(id));
    }
}
