package com.zjguide.web.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 硬件库页面。
 *
 * <p>筛选与分页由页面脚本调用 {@code /api/hardware}，条件写在 URL 里，可直接分享。</p>
 */
@Controller
public class HardwareController {

    /** 硬件列表页（H02）。 */
    @GetMapping("/hardware")
    public String list(Model model) {
        model.addAttribute("pageTitle", "硬件库");
        return "hardware-list";
    }
}
