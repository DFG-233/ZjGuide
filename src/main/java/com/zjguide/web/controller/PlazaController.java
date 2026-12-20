package com.zjguide.web.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 方案广场页面（B07）。公开可访问；用真实 Controller 保证导航栏登录态注入。
 */
@Controller
public class PlazaController {

    @GetMapping("/plaza")
    public String plaza(Model model) {
        model.addAttribute("pageTitle", "方案广场");
        return "plaza";
    }
}
