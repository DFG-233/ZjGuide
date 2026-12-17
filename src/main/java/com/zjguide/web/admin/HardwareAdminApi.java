package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.hardware.HardwareAdminService;
import com.zjguide.service.hardware.dto.HardwareAdminView;
import com.zjguide.service.hardware.dto.HardwareUpsertRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 后台硬件管理接口（FR-AD-03）。
 *
 * <p>/admin/api/** 由 AdminInterceptor 统一保护：游客 401、普通用户 403、管理员放行。</p>
 */
@RestController
@RequestMapping("/admin/api/hardware")
public class HardwareAdminApi {

    private final HardwareAdminService adminService;

    public HardwareAdminApi(HardwareAdminService adminService) {
        this.adminService = adminService;
    }

    /** 列表含下架型号，支持类目 / 状态 / 关键字过滤。 */
    @GetMapping
    public ApiResponse<List<HardwareAdminView>> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(adminService.list(category, status, keyword));
    }

    @GetMapping("/{id}")
    public ApiResponse<HardwareAdminView> detail(@PathVariable Long id) {
        return ApiResponse.ok(adminService.detail(id));
    }

    @PostMapping
    public ApiResponse<HardwareAdminView> create(@RequestBody HardwareUpsertRequest request) {
        return ApiResponse.ok(adminService.create(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<HardwareAdminView> update(@PathVariable Long id,
                                                 @RequestBody HardwareUpsertRequest request) {
        return ApiResponse.ok(adminService.update(id, request));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<HardwareAdminView> updateStatus(@PathVariable Long id,
                                                       @RequestBody StatusUpdate body) {
        return ApiResponse.ok(adminService.updateStatus(id, body == null ? null : body.status()));
    }

    /** 无引用时物理删除；有报价 / 方案 / 别名引用返回 400，提示改为下架。 */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        adminService.delete(id);
        return ApiResponse.ok(null);
    }

    public record StatusUpdate(Integer status) {
    }
}
