package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.BuildService;
import com.zjguide.service.dto.BuildDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 游客分享浏览接口（B04）。
 *
 * <p>路径 {@code /api/share/**} 不在 {@code LoginInterceptor} 拦截清单内，
 * 游客可匿名访问；可见范围（仅公开方案）由 {@link BuildService#getSharedByCode(String)}
 * 单点校验，本类不重复判断状态或身份。</p>
 */
@RestController
@RequestMapping("/api/share")
public class ShareApi {

    private final BuildService buildService;

    public ShareApi(BuildService buildService) {
        this.buildService = buildService;
    }

    /** 按分享码只读浏览公开方案；非公开/不存在返回 404。 */
    @GetMapping("/{code}")
    public ApiResponse<BuildDetail> getByCode(@PathVariable String code) {
        return ApiResponse.ok(buildService.getSharedByCode(code));
    }
}
