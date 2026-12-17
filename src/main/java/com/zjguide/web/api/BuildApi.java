package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.BuildService;
import com.zjguide.service.dto.BuildDetail;
import com.zjguide.service.dto.BuildSaveCommand;
import com.zjguide.service.dto.BuildSummary;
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

    public BuildApi(BuildService buildService) {
        this.buildService = buildService;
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
