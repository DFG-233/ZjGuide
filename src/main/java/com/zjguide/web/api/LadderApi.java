package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.hardware.LadderService;
import com.zjguide.service.hardware.dto.LadderView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 性能天梯图接口（P04，FR-LD-01）。
 *
 * <p>游客可访问：{@code /api/ladder} 不在登录拦截范围内。</p>
 */
@RestController
@RequestMapping("/api/ladder")
public class LadderApi {

    private final LadderService ladderService;

    public LadderApi(LadderService ladderService) {
        this.ladderService = ladderService;
    }

    /** 类目天梯：在售型号按性能分降序。 */
    @GetMapping
    public ApiResponse<LadderView> ladder(
            @RequestParam(value = "category", required = false) String category) {
        return ApiResponse.ok(ladderService.ladder(category));
    }
}
