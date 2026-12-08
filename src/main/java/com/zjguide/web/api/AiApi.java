package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.ai.AiRecommendationService;
import com.zjguide.service.ai.dto.AiRecommendRequest;
import com.zjguide.service.ai.dto.AiRecommendResponse;
import com.zjguide.service.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 推荐接口。
 *
 * <p>登录校验由 {@code LoginInterceptor} 负责：未登录请求在进入本类前已被拦下，
 * 返回 401 且不落日志、不消耗模型额度（FR-AI-01）。</p>
 *
 * <p>本类内部再用 {@code requireLogin()} 取用户：拦截器是唯一防线时，
 * 一旦规则被人误改就会静默失守；多一道检查成本很低。</p>
 */
@RestController
@RequestMapping("/api/ai")
public class AiApi {

    private final AiRecommendationService recommendationService;
    private final CurrentUserService currentUserService;

    public AiApi(AiRecommendationService recommendationService,
                 CurrentUserService currentUserService) {
        this.recommendationService = recommendationService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/recommend")
    public ApiResponse<AiRecommendResponse> recommend(@Valid @RequestBody AiRecommendRequest request) {
        Long userId = currentUserService.requireLogin().id();
        return ApiResponse.ok(recommendationService.recommend(userId, request));
    }
}
