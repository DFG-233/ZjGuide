package com.zjguide.web.admin;

import com.zjguide.service.inspection.DataInspectionService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 数据巡检页面（X03 / FR-AD-10）。
 *
 * <p>报告为一次性只读结论，服务端直出即可，不额外引入页面脚本。
 * /admin/** 由 AdminInterceptor 保护，游客跳登录、普通用户 403。</p>
 */
@Controller
public class InspectionPageController {

    private final DataInspectionService inspectionService;

    public InspectionPageController(DataInspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @GetMapping("/admin/inspection")
    public String inspectionPage(Model model) {
        model.addAttribute("pageTitle", "数据巡检");
        model.addAttribute("report", inspectionService.inspect());
        return "admin/inspection";
    }
}
