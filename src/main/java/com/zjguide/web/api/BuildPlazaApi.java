package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.BuildService;
import com.zjguide.service.dto.BuildPlazaPage;
import com.zjguide.web.form.BuildPlazaQueryForm;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 方案广场接口（B07）：公开只读，游客可用。
 *
 * <p>{@code /api/plaza} 不在登录拦截清单内，可见范围由
 * {@link BuildService#listPublic(BuildPlazaQueryForm)} 单点校验。</p>
 */
@RestController
@RequestMapping("/api/plaza")
public class BuildPlazaApi {

    private final BuildService buildService;

    public BuildPlazaApi(BuildService buildService) {
        this.buildService = buildService;
    }

    @GetMapping
    public ApiResponse<BuildPlazaPage> list(@Valid BuildPlazaQueryForm form) {
        return ApiResponse.ok(buildService.listPublic(form));
    }
}
