package com.zjguide.web.admin;

import com.zjguide.common.ApiResponse;
import com.zjguide.engine.CompatEngine;
import com.zjguide.engine.CompatResult;
import com.zjguide.service.CompatRuleService;
import com.zjguide.service.dto.CompatPreviewRequest;
import com.zjguide.service.dto.CompatRuleView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 兼容规则管理接口（FR-CP-12、FR-AD-06）。
 *
 * <p>路径以 {@code /admin/api/} 开头，由 {@code AdminInterceptor} 统一做管理员校验：
 * 游客 401、普通用户 403、管理员放行。本类只负责规则配置的读写与试算，
 * 判定逻辑仍由 {@link CompatEngine} 代码固定，数据库配置不参与判定。</p>
 */
@RestController
@RequestMapping("/admin/api/compat-rules")
public class CompatRuleApi {

    private final CompatRuleService ruleService;
    private final CompatEngine compatEngine;

    public CompatRuleApi(CompatRuleService ruleService, CompatEngine compatEngine) {
        this.ruleService = ruleService;
        this.compatEngine = compatEngine;
    }

    @GetMapping
    public ApiResponse<List<CompatRuleView>> list() {
        return ApiResponse.ok(ruleService.list());
    }

    @PutMapping("/{code}/cond")
    public ApiResponse<CompatRuleView> updateCond(@PathVariable String code,
                                                  @RequestBody CondUpdate body) {
        return ApiResponse.ok(ruleService.updateCond(code, body.cond()));
    }

    @PutMapping("/{code}/message")
    public ApiResponse<CompatRuleView> updateMessage(@PathVariable String code,
                                                     @RequestBody MessageUpdate body) {
        return ApiResponse.ok(ruleService.updateMessage(code, body.messageTemplate()));
    }

    @PutMapping("/{code}/enabled")
    public ApiResponse<CompatRuleView> updateEnabled(@PathVariable String code,
                                                     @RequestBody EnabledUpdate body) {
        return ApiResponse.ok(ruleService.updateEnabled(code, body.enabled()));
    }

    /** 规则试算：调用引擎对一组配件给出 11 条判定，不改判定、不落库。 */
    @PostMapping("/preview")
    public ApiResponse<List<CompatResult>> preview(@RequestBody CompatPreviewRequest request) {
        CompatPreviewRequest safe = request == null
                ? new CompatPreviewRequest(java.util.Map.of(), java.util.Map.of()) : request;
        return ApiResponse.ok(compatEngine.check(safe.toSelected(), safe.toQuantities()));
    }

    public record CondUpdate(String cond) {
    }

    public record MessageUpdate(String messageTemplate) {
    }

    public record EnabledUpdate(Integer enabled) {
    }
}
