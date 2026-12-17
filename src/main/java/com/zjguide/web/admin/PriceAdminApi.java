package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.price.PriceAdminService;
import com.zjguide.service.price.dto.PriceImportResult;
import com.zjguide.service.price.dto.PriceRecordRequest;
import com.zjguide.service.price.dto.PriceRecordView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 后台报价管理接口（P03，FR-AD-05）。
 *
 * <p>/admin/api/** 由 AdminInterceptor 统一保护：游客 401、普通用户 403、管理员放行。</p>
 */
@RestController
@RequestMapping("/admin/api/prices")
public class PriceAdminApi {

    private final PriceAdminService adminService;

    public PriceAdminApi(PriceAdminService adminService) {
        this.adminService = adminService;
    }

    /** 按型号查看全部报价快照，新的在前。 */
    @GetMapping
    public ApiResponse<List<PriceRecordView>> list(
            @RequestParam(value = "hardwareId", required = false) Long hardwareId) {
        return ApiResponse.ok(adminService.listByHardware(hardwareId));
    }

    /** 单条录入。 */
    @PostMapping
    public ApiResponse<PriceRecordView> record(@RequestBody PriceRecordRequest request) {
        return ApiResponse.ok(adminService.record(request));
    }

    /** CSV 导入：逐行校验，脏行跳过并返回逐行报错。 */
    @PostMapping("/import")
    public ApiResponse<PriceImportResult> importCsv(
            @RequestParam(value = "file", required = false) MultipartFile file) {
        return ApiResponse.ok(adminService.importCsv(file));
    }
}
