package com.zjguide.web.controller;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.service.BuildService;
import com.zjguide.service.CurrentUserService;
import com.zjguide.service.FavoriteService;
import com.zjguide.service.dto.BuildDetail;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * 我的配置页面（U04 / FR-US-03）。
 *
 * <p>/my/** 由 LoginInterceptor 统一拦截；所有读写都复用 BuildService（B03），
 * 所有权校验也在服务层完成，页面不另写保存/删除逻辑。</p>
 */
@Controller
@RequestMapping("/my")
public class MyBuildController {

    private final BuildService buildService;
    private final CurrentUserService currentUserService;
    private final FavoriteService favoriteService;

    public MyBuildController(BuildService buildService, CurrentUserService currentUserService,
                             FavoriteService favoriteService) {
        this.buildService = buildService;
        this.currentUserService = currentUserService;
        this.favoriteService = favoriteService;
    }

    /** 我的配置列表页。 */
    @GetMapping("/builds")
    public String list(Model model) {
        requireLogin();
        model.addAttribute("pageTitle", "我的配置");
        return "my/builds";
    }

    /** 本人方案详情/编辑页。 */
    @GetMapping("/builds/{id}")
    public String detail(@PathVariable Long id, Model model) {
        requireLogin();
        BuildDetail detail = buildService.getMine(id);
        model.addAttribute("pageTitle", detail.title() + " - 我的配置");
        model.addAttribute("detail", detail);
        return "my/build-detail";
    }

    /** 我的收藏列表页（U05）。 */
    @GetMapping("/favorites")
    public String favorites(Model model) {
        requireLogin();
        model.addAttribute("pageTitle", "我的收藏");
        return "my/favorites";
    }

    private void requireLogin() {
        if (currentUserService.getCurrentUser().isEmpty()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先登录");
        }
    }
}
