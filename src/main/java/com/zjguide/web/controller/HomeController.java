package com.zjguide.web.controller;

import com.zjguide.service.dto.BuildSlotView;
import com.zjguide.service.hardware.HardwareCategory;
import com.zjguide.service.hardware.HardwareQueryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Arrays;
import java.util.List;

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

    /** 模拟攒机页（B01）：九槽位服务端渲染，选件交互见 build.js。 */
    @GetMapping("/build")
    public String build(Model model) {
        model.addAttribute("pageTitle", "模拟攒机");
        model.addAttribute("slots", buildSlots());
        return "build";
    }

    /** 九个槽位视图，顺序与枚举一致；显示器标记为「可不需要」。 */
    private List<BuildSlotView> buildSlots() {
        return Arrays.stream(HardwareCategory.values())
                .map(category -> new BuildSlotView(
                        category.code(),
                        category.label(),
                        category == HardwareCategory.MONITOR))
                .toList();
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
