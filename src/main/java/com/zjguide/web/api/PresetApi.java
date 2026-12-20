package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.BuildService;
import com.zjguide.service.dto.BuildDetail;
import com.zjguide.service.dto.BuildSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台预置方案只读接口（B05）。
 *
 * <p>{@code /api/presets/**} 不在登录拦截清单内，游客可匿名浏览；可见范围
 * （仅 PRESET、启用、无归属）由 {@link BuildService#listPresets()} 与
 * {@link BuildService#getPreset(Long)} 单点校验。</p>
 */
@RestController
@RequestMapping("/api/presets")
public class PresetApi {

    private final BuildService buildService;

    public PresetApi(BuildService buildService) {
        this.buildService = buildService;
    }

    @GetMapping
    public ApiResponse<List<BuildSummary>> list() {
        return ApiResponse.ok(buildService.listPresets());
    }

    @GetMapping("/{id}")
    public ApiResponse<BuildDetail> detail(@PathVariable Long id) {
        return ApiResponse.ok(buildService.getPreset(id));
    }
}
