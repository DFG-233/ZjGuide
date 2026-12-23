package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.ai.AiConfigService;
import com.zjguide.service.ai.dto.AiConfigSaveRequest;
import com.zjguide.service.ai.dto.AiConfigStatus;
import com.zjguide.service.ai.dto.AiConfigTestResult;
import com.zjguide.service.ai.dto.AiConfigView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * AI 供应商配置管理接口（FR-AD-08）。
 *
 * <p>/admin/api/** 由 AdminInterceptor 统一保护：游客 401、普通用户 403、管理员放行。</p>
 */
@RestController
@RequestMapping("/admin/api/ai-configs")
public class AiConfigApi {

    private final AiConfigService configService;

    public AiConfigApi(AiConfigService configService) {
        this.configService = configService;
    }

    @GetMapping("/status")
    public ApiResponse<AiConfigStatus> status() {
        return ApiResponse.ok(new AiConfigStatus(configService.isKeySecretConfigured()));
    }

    @GetMapping
    public ApiResponse<List<AiConfigView>> list() {
        return ApiResponse.ok(configService.list());
    }

    @PostMapping
    public ApiResponse<AiConfigView> create(@RequestBody AiConfigSaveRequest request) {
        return ApiResponse.ok(configService.create(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<AiConfigView> update(@PathVariable Long id,
                                           @RequestBody AiConfigSaveRequest request) {
        return ApiResponse.ok(configService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        configService.delete(id);
        return ApiResponse.ok(null);
    }

    @PutMapping("/{id}/default")
    public ApiResponse<AiConfigView> setDefault(@PathVariable Long id) {
        return ApiResponse.ok(configService.setDefault(id));
    }

    @PostMapping("/{id}/test")
    public ApiResponse<AiConfigTestResult> test(@PathVariable Long id) {
        return ApiResponse.ok(configService.test(id));
    }
}
