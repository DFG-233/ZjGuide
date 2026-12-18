package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.hardware.HardwareAliasService;
import com.zjguide.service.hardware.dto.AliasView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 型号别名管理接口（H03，FR-HW-06 / FR-AD-04）。
 *
 * <p>/admin/api/** 由 AdminInterceptor 统一保护：游客 401、普通用户 403、管理员放行。</p>
 */
@RestController
@RequestMapping("/admin/api/hardware/{hardwareId}/aliases")
public class HardwareAliasAdminApi {

    private final HardwareAliasService aliasService;

    public HardwareAliasAdminApi(HardwareAliasService aliasService) {
        this.aliasService = aliasService;
    }

    @GetMapping
    public ApiResponse<List<AliasView>> list(@PathVariable Long hardwareId) {
        return ApiResponse.ok(aliasService.list(hardwareId));
    }

    @PostMapping
    public ApiResponse<AliasView> add(@PathVariable Long hardwareId,
                                      @RequestBody AliasRequest body) {
        return ApiResponse.ok(aliasService.add(hardwareId, body == null ? null : body.alias()));
    }

    @DeleteMapping("/{aliasId}")
    public ApiResponse<Void> delete(@PathVariable Long hardwareId, @PathVariable Long aliasId) {
        aliasService.delete(hardwareId, aliasId);
        return ApiResponse.ok(null);
    }

    public record AliasRequest(String alias) {
    }
}
