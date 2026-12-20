package com.zjguide.web.controller;

import com.zjguide.engine.CompatLevel;
import com.zjguide.engine.CompatResult;
import com.zjguide.service.BuildService;
import com.zjguide.service.dto.BuildDetail;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 平台预置方案浏览页（B05）。
 *
 * <p>列表与详情均为游客可读；可见范围由 {@link BuildService#listPresets()} /
 * {@link BuildService#getPreset(Long)} 校验，非 PRESET 或非启用统一 404。</p>
 */
@Controller
public class PresetController {

    private final BuildService buildService;

    public PresetController(BuildService buildService) {
        this.buildService = buildService;
    }

    @GetMapping("/presets")
    public String list(Model model) {
        model.addAttribute("pageTitle", "平台预置方案");
        model.addAttribute("presets", buildService.listPresets());
        return "presets";
    }

    @GetMapping("/presets/{id}")
    public String detail(@PathVariable Long id, Model model) {
        BuildDetail detail = buildService.getPreset(id);
        List<CompatResult> issues = detail.compatResults().stream()
                .filter(result -> result.level() != CompatLevel.OK)
                .toList();
        model.addAttribute("pageTitle", detail.title() + " - 平台预置");
        model.addAttribute("detail", detail);
        model.addAttribute("issues", issues);
        return "preset-detail";
    }
}
