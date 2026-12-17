package com.zjguide.web.controller;

import com.zjguide.service.BuildService;
import com.zjguide.service.dto.BuildDetail;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.time.format.DateTimeFormatter;

/**
 * 游客分享浏览页（B04）。
 *
 * <p>路径 {@code /share/**} 不在 {@code LoginInterceptor} 拦截清单内，游客可直接打开
 * 分享链接。用真实 {@code @Controller} 而非 view controller，确保 {@code @ControllerAdvice}
 * 注入 currentUser，导航栏能正确显示登录状态。可见范围由 {@link BuildService#getSharedByCode(String)}
 * 校验；非公开/不存在时抛 404，由 {@code GlobalExceptionHandler} 渲染错误页。</p>
 */
@Controller
public class ShareController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final BuildService buildService;

    public ShareController(BuildService buildService) {
        this.buildService = buildService;
    }

    /** 按分享码展示公开方案详情。 */
    @GetMapping("/share/{code}")
    public String share(@PathVariable String code, Model model) {
        BuildDetail detail = buildService.getSharedByCode(code);
        model.addAttribute("pageTitle", detail.title() + " - 方案分享");
        model.addAttribute("detail", detail);
        model.addAttribute("sharedDate", detail.createdAt() == null
                ? "" : detail.createdAt().format(DATE_FORMATTER));
        return "share";
    }
}
