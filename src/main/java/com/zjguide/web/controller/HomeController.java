package com.zjguide.web.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 首页。
 */
@Controller
public class HomeController {

    @GetMapping({"/home", "/index"})
    public String home(Model model) {
        model.addAttribute("pageTitle", "ZjGuide 攒机指南");
        return "index";
    }
}
