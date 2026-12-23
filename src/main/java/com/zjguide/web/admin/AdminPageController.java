package com.zjguide.web.admin;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理后台页面入口（A06、C04）。
 *
 * <p>按项目约定新增页面使用真实控制器而非 addViewController，确保公共导航栏可拿到 currentUser。</p>
 */
@Controller
public class AdminPageController {

    @GetMapping("/admin")
    public String adminHome() {
        return "redirect:/admin/dashboard";
    }

    /** 仪表盘（X01 / FR-AD-02）：后台首页。 */
    @GetMapping("/admin/dashboard")
    public String dashboardPage(Model model) {
        model.addAttribute("pageTitle", "仪表盘");
        return "admin/dashboard";
    }

    @GetMapping("/admin/ai-config")
    public String aiConfigPage(Model model) {
        model.addAttribute("pageTitle", "AI 配置管理");
        return "admin/ai-config";
    }

    @GetMapping("/admin/ai-prompts")
    public String aiPromptsPage(Model model) {
        model.addAttribute("pageTitle", "提示词管理");
        return "admin/ai-prompts";
    }

    /** AI 调用日志（D4）：排查降级与超时原因的管理页面。 */
    @GetMapping("/admin/ai-logs")
    public String aiLogsPage(Model model) {
        model.addAttribute("pageTitle", "AI 调用日志");
        return "admin/ai-logs";
    }

    @GetMapping("/admin/compat-rule")
    public String compatRulePage(Model model) {
        model.addAttribute("pageTitle", "兼容规则管理");
        return "admin/compat-rule";
    }

    @GetMapping("/admin/hardware")
    public String hardwarePage(Model model) {
        model.addAttribute("pageTitle", "硬件库管理");
        return "admin/hardware";
    }

    @GetMapping("/admin/price")
    public String pricePage(Model model) {
        model.addAttribute("pageTitle", "报价管理");
        return "admin/price";
    }
}