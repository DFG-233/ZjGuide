package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.dashboard.DashboardStatsService;
import com.zjguide.service.dashboard.dto.DashboardStats;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 仪表盘统计接口（X01 / FR-AD-02）。
 *
 * <p>/admin/api/** 由 AdminInterceptor 统一保护：游客 401、普通用户 403。</p>
 */
@RestController
@RequestMapping("/admin/api/dashboard")
public class DashboardApi {

    private final DashboardStatsService statsService;

    public DashboardApi(DashboardStatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/stats")
    public ApiResponse<DashboardStats> stats() {
        return ApiResponse.ok(statsService.load());
    }
}
