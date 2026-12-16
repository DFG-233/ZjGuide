package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.ai.AiCallLogQueryService;
import com.zjguide.service.ai.dto.AiCallLogPage;
import com.zjguide.service.ai.dto.AiCallLogStats;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 调用日志管理接口（FR-AI-09）。
 *
 * <p>/admin/api/** 由 AdminInterceptor 统一保护：游客 401、普通用户 403、管理员放行。</p>
 */
@RestController
@RequestMapping("/admin/api/ai-logs")
public class AiCallLogApi {

    private final AiCallLogQueryService queryService;

    public AiCallLogApi(AiCallLogQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public ApiResponse<AiCallLogPage> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ApiResponse.ok(queryService.list(page, size, status, model, from, to));
    }

    @GetMapping("/stats")
    public ApiResponse<AiCallLogStats> stats(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ApiResponse.ok(queryService.stats(from, to));
    }
}
