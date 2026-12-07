package com.zjguide.web.controller;

import com.zjguide.service.CurrentUserService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * AI 导购页面。
 *
 * <p>按 FR-AI-01：未登录用户点击导航入口应跳转登录页并回跳；已登录用户看到输入框。
 * 拦截由 LoginInterceptor 负责，此处的未登录分支主要处理被直接放行的情况。</p>
 */
@Controller
public class AiController {

    private final CurrentUserService currentUserService;

    public AiController(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @GetMapping("/ai")
    public String aiPage(Model model, RedirectAttributes redirectAttributes) {
        if (currentUserService.getCurrentUser().isEmpty()) {
            // 双保险：即使拦截器规则被调整，这里仍不让匿名用户看到输入框
            redirectAttributes.addFlashAttribute("message", "AI 导购需要登录后使用");
            return "redirect:/login?returnUrl=/ai";
        }
        model.addAttribute("pageTitle", "AI 智能导购");
        return "ai";
    }
}
