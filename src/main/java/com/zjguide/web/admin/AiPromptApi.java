package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.ai.AiPromptService;
import com.zjguide.service.ai.dto.AiPromptSaveRequest;
import com.zjguide.service.ai.dto.AiPromptView;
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
 * AI 提示词版本管理接口（FR-AD-09）。
 *
 * <p>/admin/api/** 由 AdminInterceptor 统一保护。</p>
 */
@RestController
@RequestMapping("/admin/api/ai-prompts")
public class AiPromptApi {

    private final AiPromptService promptService;

    public AiPromptApi(AiPromptService promptService) {
        this.promptService = promptService;
    }

    @GetMapping
    public ApiResponse<List<AiPromptView>> list(@RequestParam(required = false) String code) {
        return ApiResponse.ok(promptService.list(code));
    }

    @GetMapping("/{id}")
    public ApiResponse<AiPromptView> get(@PathVariable Long id) {
        return ApiResponse.ok(promptService.get(id));
    }

    @PostMapping
    public ApiResponse<AiPromptView> create(@RequestBody AiPromptSaveRequest request) {
        return ApiResponse.ok(promptService.createVersion(request));
    }

    @PutMapping("/{id}/enable")
    public ApiResponse<AiPromptView> enable(@PathVariable Long id) {
        return ApiResponse.ok(promptService.enable(id));
    }
}
