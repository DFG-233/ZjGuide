package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.BuildCheckService;
import com.zjguide.service.BuildService;
import com.zjguide.service.BuildSwapService;
import com.zjguide.service.dto.BuildCheckRequest;
import com.zjguide.service.dto.BuildCheckResult;
import com.zjguide.service.dto.BuildDetail;
import com.zjguide.service.dto.BuildSaveCommand;
import com.zjguide.service.dto.BuildSummary;
import com.zjguide.service.dto.BuildSwapRequest;
import com.zjguide.service.dto.BuildSwapResult;
import jakarta.validation.Valid;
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
 * 方案统一操作接口（B03）。
 *
 * <p>甲 U04/U05、乙 X01 与后续 B04/B05/R04 均调用本接口，不另写保存逻辑。
 * 权限由 {@code LoginInterceptor} 与本服务的 {@code CurrentUserService} 共同保证。</p>
 */
@RestController
@RequestMapping("/api/build")
public class BuildApi {

    private final BuildService buildService;
    private final BuildCheckService buildCheckService;
    private final BuildSwapService buildSwapService;

    public BuildApi(BuildService buildService, BuildCheckService buildCheckService,
                    BuildSwapService buildSwapService) {
        this.buildService = buildService;
        this.buildCheckService = buildCheckService;
        this.buildSwapService = buildSwapService;
    }

    /**
     * 攒机实时试算（B02）：按槽位明细返回总价与 block/warn，只读不落库。
     *
     * <p>游客可用（攒机页本身游客可访问，试算无副作用）；保存仍由下面的接口强制登录。</p>
     */
    @PostMapping("/check")
    public ApiResponse<BuildCheckResult> check(@Valid @RequestBody BuildCheckRequest request) {
        return ApiResponse.ok(buildCheckService.check(request.items()));
    }

    /**
     * 攒机一键改配候选（B06）：只读返回同档位替代件、价差/性能差与替换后试算结果。
     *
     * <p>游客可用（与攒机页和 B02 试算一致）；不落库、不改保存语义。</p>
     */
    @PostMapping("/swap-options")
    public ApiResponse<BuildSwapResult> swapOptions(@Valid @RequestBody BuildSwapRequest request) {
        return ApiResponse.ok(buildSwapService.options(request));
    }

    @PostMapping
    public ApiResponse<BuildDetail> create(@Valid @RequestBody BuildSaveCommand command) {
        return ApiResponse.ok(buildService.create(command));
    }

    @PutMapping("/{id}")
    public ApiResponse<BuildDetail> update(@PathVariable Long id,
                                           @Valid @RequestBody BuildSaveCommand command) {
        return ApiResponse.ok(buildService.update(id, command));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        buildService.delete(id);
        return ApiResponse.ok(null);
    }

    @GetMapping
    public ApiResponse<List<BuildSummary>> listMine() {
        return ApiResponse.ok(buildService.listMine());
    }

    @GetMapping("/{id}")
    public ApiResponse<BuildDetail> getMine(@PathVariable Long id) {
        return ApiResponse.ok(buildService.getMine(id));
    }
}
