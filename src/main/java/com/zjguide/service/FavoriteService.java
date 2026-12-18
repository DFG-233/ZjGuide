package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.Favorite;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.FavoriteMapper;
import com.zjguide.service.dto.FavoriteBuildView;
import com.zjguide.service.dto.FavoriteState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 方案收藏（U05 / FR-US-04）。
 *
 * <p>收藏和取消幂等：重复收藏不报错、不产生重复记录；取消不存在的收藏也返回成功。
 * 收藏记录以当前登录用户写入，不接受客户端传 userId。</p>
 */
@Service
@Transactional
public class FavoriteService {

    private static final Logger log = LoggerFactory.getLogger(FavoriteService.class);
    private static final int STATUS_PUBLIC = 1;
    private static final int STATUS_OFFLINE = 2;

    private final FavoriteMapper favoriteMapper;
    private final BuildMapper buildMapper;
    private final CurrentUserService currentUserService;

    public FavoriteService(FavoriteMapper favoriteMapper,
                           BuildMapper buildMapper,
                           CurrentUserService currentUserService) {
        this.favoriteMapper = favoriteMapper;
        this.buildMapper = buildMapper;
        this.currentUserService = currentUserService;
    }

    /** 收藏方案（幂等）；仅本人方案或公开方案可收藏。 */
    public FavoriteState favorite(Long buildId) {
        Long userId = currentUserService.requireLogin().id();
        Build build = requireCollectable(buildId, userId);

        Favorite existing = findFavorite(userId, build.getId());
        if (existing != null) {
            return new FavoriteState(build.getId(), true);
        }
        Favorite favorite = new Favorite();
        favorite.setUserId(userId);
        favorite.setBuildId(build.getId());
        favorite.setCreatedAt(LocalDateTime.now());
        try {
            favoriteMapper.insert(favorite);
        } catch (DuplicateKeyException ex) {
            // 并发重复收藏撞唯一键，视为已收藏成功
            log.debug("重复收藏被唯一键拦截，按已收藏处理：userId={}, buildId={}", userId, build.getId());
        }
        return new FavoriteState(build.getId(), true);
    }

    /** 取消收藏（幂等）；未收藏也返回成功。方案不存在时 404。 */
    public FavoriteState unfavorite(Long buildId) {
        Long userId = currentUserService.requireLogin().id();
        if (buildId == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在");
        }
        if (buildMapper.selectById(buildId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在");
        }
        favoriteMapper.delete(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getBuildId, buildId));
        return new FavoriteState(buildId, false);
    }

    /** 查询当前用户是否已收藏指定方案。 */
    @Transactional(readOnly = true)
    public FavoriteState status(Long buildId) {
        Long userId = currentUserService.requireLogin().id();
        if (buildId == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在");
        }
        boolean favorited = findFavorite(userId, buildId) != null;
        return new FavoriteState(buildId, favorited);
    }

    /** 我的收藏列表，按收藏时间倒序；不可访问的方案保留条目并标记 accessible=false。 */
    @Transactional(readOnly = true)
    public List<FavoriteBuildView> listMine() {
        Long userId = currentUserService.requireLogin().id();
        List<Favorite> favorites = favoriteMapper.selectList(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .orderByDesc(Favorite::getCreatedAt)
                .orderByDesc(Favorite::getId));
        if (favorites.isEmpty()) {
            return List.of();
        }
        List<Long> buildIds = favorites.stream().map(Favorite::getBuildId).distinct().toList();
        Map<Long, Build> buildById = buildMapper.selectBatchIds(buildIds).stream()
                .collect(Collectors.toMap(Build::getId, Function.identity()));
        List<FavoriteBuildView> result = new ArrayList<>(favorites.size());
        for (Favorite favorite : favorites) {
            Build build = buildById.get(favorite.getBuildId());
            if (build == null) {
                // 方案已被删除（B03 删除事务会清理 favorite，正常不出现）；防御性跳过
                continue;
            }
            result.add(toView(build, favorite));
        }
        return result;
    }

    private FavoriteBuildView toView(Build build, Favorite favorite) {
        boolean publicBuild = build.getStatus() != null && build.getStatus() == STATUS_PUBLIC;
        boolean offline = build.getStatus() != null && build.getStatus() == STATUS_OFFLINE;
        boolean preset = "PRESET".equals(build.getSource());
        boolean accessible = !offline && !preset && (publicBuild || favorite.getUserId().equals(build.getUserId()));
        return new FavoriteBuildView(build.getId(), build.getTitle(), build.getSource(), build.getStatus(),
                build.getTotalPrice(), build.getShareCode(), favorite.getCreatedAt(),
                build.getUpdatedAt(), accessible);
    }

    private Build requireCollectable(Long buildId, Long userId) {
        if (buildId == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在");
        }
        Build build = buildMapper.selectById(buildId);
        if (build == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在");
        }
        if (build.getStatus() != null && build.getStatus() == STATUS_OFFLINE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "方案已下架，不能收藏");
        }
        if ("PRESET".equals(build.getSource())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "预置方案暂不支持收藏");
        }
        boolean mine = userId.equals(build.getUserId());
        boolean publicBuild = build.getStatus() != null && build.getStatus() == STATUS_PUBLIC;
        if (!mine && !publicBuild) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权收藏该方案");
        }
        return build;
    }

    private Favorite findFavorite(Long userId, Long buildId) {
        return favoriteMapper.selectOne(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getBuildId, buildId)
                .last("limit 1"));
    }
}
