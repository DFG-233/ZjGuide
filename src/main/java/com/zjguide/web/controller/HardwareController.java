package com.zjguide.web.controller;

import com.zjguide.service.hardware.HardwareDetailService;
import com.zjguide.service.hardware.dto.HardwareDetail;
import com.zjguide.service.price.HardwarePriceTrendService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 硬件库页面：列表（H02）与详情（H04，含 P05 价格趋势）。
 *
 * <p>筛选与分页由页面脚本调用 {@code /api/hardware}；详情页服务端直出，
 * 保证分享链接打开即可看到价格，不必等第二次请求。</p>
 */
@Controller
public class HardwareController {

    private final HardwareDetailService hardwareDetailService;
    private final HardwarePriceTrendService priceTrendService;

    public HardwareController(HardwareDetailService hardwareDetailService,
                              HardwarePriceTrendService priceTrendService) {
        this.hardwareDetailService = hardwareDetailService;
        this.priceTrendService = priceTrendService;
    }

    /** 硬件列表页（H02）。 */
    @GetMapping("/hardware")
    public String list(Model model) {
        model.addAttribute("pageTitle", "硬件库");
        return "hardware-list";
    }

    /**
     * 硬件详情页（H04）。不存在时由全局异常处理返回 404。
     *
     * @param days 价格趋势时间窗，缺省 30 天；越界由趋势服务按 400 处理
     */
    @GetMapping("/hardware/{id}")
    public String detail(@PathVariable Long id,
                         @RequestParam(value = "days", required = false) String days,
                         Model model) {
        HardwareDetail detail = hardwareDetailService.detail(id);
        model.addAttribute("pageTitle", detail.brand() + " " + detail.model());
        model.addAttribute("detail", detail);
        model.addAttribute("trend", priceTrendService.trend(id, HardwarePriceTrendService.parseDays(days)));
        return "hardware-detail";
    }
}
