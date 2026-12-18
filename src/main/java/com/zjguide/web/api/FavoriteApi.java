package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import com.zjguide.service.FavoriteService;
import com.zjguide.service.dto.FavoriteBuildView;
import com.zjguide.service.dto.FavoriteState;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 方案收藏接口（U05 / FR-US-04）。
 *
 * <p>/api/build/** 与 /api/favorite/** 由 LoginInterceptor 统一拦截：未登录 401、不写库。</p>
 */
@RestController
@RequestMapping("/api")
public class FavoriteApi {

    private final FavoriteService favoriteService;

    public FavoriteApi(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    /** 收藏方案（幂等）。 */
    @PostMapping("/build/{id}/favorite")
    public ApiResponse<FavoriteState> favorite(@PathVariable Long id) {
        return ApiResponse.ok(favoriteService.favorite(id));
    }

    /** 取消收藏（幂等）。 */
    @DeleteMapping("/build/{id}/favorite")
    public ApiResponse<FavoriteState> unfavorite(@PathVariable Long id) {
        return ApiResponse.ok(favoriteService.unfavorite(id));
    }

    /** 查询当前用户是否已收藏。 */
    @GetMapping("/build/{id}/favorite")
    public ApiResponse<FavoriteState> status(@PathVariable Long id) {
        return ApiResponse.ok(favoriteService.status(id));
    }

    /** 我的收藏列表，按收藏时间倒序。 */
    @GetMapping("/favorite/list")
    public ApiResponse<List<FavoriteBuildView>> listMine() {
        return ApiResponse.ok(favoriteService.listMine());
    }
}

