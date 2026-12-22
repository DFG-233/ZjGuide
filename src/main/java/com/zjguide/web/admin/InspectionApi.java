package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.inspection.DataInspectionService;
import com.zjguide.service.inspection.dto.InspectionReport;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据巡检接口（X03 / FR-AD-10）。
 *
 * <p>/admin/api/** 由 AdminInterceptor 统一保护：游客 401、普通用户 403。
 * 只读：不修复、不下架、不删数据。</p>
 */
@RestController
@RequestMapping("/admin/api/inspection")
public class InspectionApi {

    private final DataInspectionService inspectionService;

    public InspectionApi(DataInspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @GetMapping("/report")
    public ApiResponse<InspectionReport> report() {
        return ApiResponse.ok(inspectionService.inspect());
    }
}
