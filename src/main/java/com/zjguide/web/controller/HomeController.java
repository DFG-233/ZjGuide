package com.zjguide.web.controller;

import com.zjguide.service.hardware.HardwareQueryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 静态展示页面。
 *
 * <p><strong>为什么不使用 WebConfig 的 addViewController</strong>：
 * addViewController 注册的路径不经过 @ControllerAdvice，
 * 导致 currentUser 模型属性不会被注入，导航栏无法显示登录状态。
 * 凡是需要使用公共导航栏的页面，都必须由真实控制器处理。</p>
 */
@Controller
public class HomeController {

    private final HardwareQueryService hardwareQueryService;

    public HomeController(HardwareQueryService hardwareQueryService) {
        this.hardwareQueryService = hardwareQueryService;
    }

    @GetMapping({"/home", "/index"})
    public String home(Model model) {
        return renderIndex(model);
    }

    /** 首页。 */
    @GetMapping("/")
    public String root(Model model) {
        return renderIndex(model);
    }

    /** 模拟攒机页（占位，待 B01 实现）。 */
    @GetMapping("/build")
    public String build(Model model) {
        model.addAttribute("pageTitle", "模拟攒机");
        return "build";
    }

    /** 性能天梯图（占位，待 P04 实现）。 */
    @GetMapping("/ladder")
    public String ladder(Model model) {
        model.addAttribute("pageTitle", "性能天梯图");
        return "ladder";
    }

    /**
     * 首页九类入口直接服务端渲染（FR-HW-01）：计数取真实在售数据，新增型号后立刻变化。
     */
    private String renderIndex(Model model) {
        model.addAttribute("pageTitle", "ZjGuide 攒机指南");
        model.addAttribute("categories", hardwareQueryService.categorySummaries());
        return "index";
    }
}
