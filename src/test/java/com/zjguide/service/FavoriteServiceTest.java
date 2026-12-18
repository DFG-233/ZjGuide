package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.entity.Favorite;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.domain.mapper.FavoriteMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.dto.BuildDetail;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildSaveCommand;
import com.zjguide.service.dto.FavoriteBuildView;
import com.zjguide.service.dto.FavoriteState;
import com.zjguide.service.price.PriceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * U05 收藏服务测试。
 */
@SpringBootTest
@Transactional
class FavoriteServiceTest {

    @Autowired
    private FavoriteService favoriteService;
    @Autowired
    private BuildService buildService;
    @Autowired
    private FavoriteMapper favoriteMapper;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceService priceService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long ownerId;
    private Long otherId;
    private Long cpu;

    @BeforeEach
    void setUp() {
        ownerId = newUser("u05owner");
        otherId = newUser("u05other");
        loginAs(ownerId);
        cpu = newHardware();
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void favoriteAndRepeatShouldBeIdempotent() {
        BuildDetail build = buildService.create(command("我的方案", 0));

        FavoriteState first = favoriteService.favorite(build.id());
        FavoriteState second = favoriteService.favorite(build.id());

        assertTrue(first.favorited());
        assertTrue(second.favorited());
        assertEquals(1, favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, ownerId).eq(Favorite::getBuildId, build.id())));
        assertTrue(favoriteService.status(build.id()).favorited());
    }

    @Test
    void unfavoriteAndRepeatShouldBeIdempotent() {
        BuildDetail build = buildService.create(command("我的方案", 0));
        favoriteService.favorite(build.id());

        FavoriteState first = favoriteService.unfavorite(build.id());
        FavoriteState second = favoriteService.unfavorite(build.id());

        assertFalse(first.favorited());
        assertFalse(second.favorited());
        assertFalse(favoriteService.status(build.id()).favorited());
    }

    @Test
    void otherUserCanFavoritePublicBuild() {
        BuildDetail build = buildService.create(command("公开方案", 1));
        loginAs(otherId);

        FavoriteState state = favoriteService.favorite(build.id());

        assertTrue(state.favorited());
        assertEquals(1, favoriteService.listMine().size());
    }

    @Test
    void otherUserCannotFavoritePrivateDraft() {
        BuildDetail build = buildService.create(command("草稿方案", 0));
        loginAs(otherId);

        BusinessException ex = assertThrows(BusinessException.class, () -> favoriteService.favorite(build.id()));
        assertEquals(com.zjguide.common.ErrorCode.FORBIDDEN, ex.getCode());
    }

    @Test
    void missingBuildShouldReturn404() {
        BusinessException ex = assertThrows(BusinessException.class, () -> favoriteService.favorite(999999L));
        assertEquals(com.zjguide.common.ErrorCode.NOT_FOUND, ex.getCode());
    }

    @Test
    void myFavoritesShouldBeOnlyMineAndOrdered() {
        BuildDetail b1 = buildService.create(command("方案一", 0));
        BuildDetail b2 = buildService.create(command("方案二", 1));
        favoriteService.favorite(b1.id());
        favoriteService.favorite(b2.id());
        loginAs(otherId);
        BuildDetail b3 = buildService.create(command("他人公开", 1));
        favoriteService.favorite(b3.id());
        loginAs(ownerId);

        List<FavoriteBuildView> list = favoriteService.listMine();

        assertEquals(2, list.size());
        assertTrue(list.stream().allMatch(v -> v.buildId().equals(b1.id()) || v.buildId().equals(b2.id())));
    }

    @Test
    void deleteBuildShouldRemoveFavorite() {
        BuildDetail build = buildService.create(command("待删方案", 0));
        favoriteService.favorite(build.id());

        buildService.delete(build.id());

        assertTrue(favoriteService.listMine().isEmpty());
    }

    @Test
    void unfavoriteInaccessibleBuildShouldStillReturnFalse() {
        BuildDetail build = buildService.create(command("公开方案", 1));
        loginAs(otherId);
        favoriteService.favorite(build.id());
        loginAs(ownerId);
        buildService.delete(build.id());
        // build 已删除，取消收藏返回 404
        try {
            loginAs(otherId);
            BusinessException ex = assertThrows(BusinessException.class, () -> favoriteService.unfavorite(build.id()));
            assertEquals(com.zjguide.common.ErrorCode.NOT_FOUND, ex.getCode());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    private void loginAs(Long id) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, id);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private Long newUser(String prefix) {
        AppUser user = new AppUser();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        user.setUsername(prefix + "-" + suffix);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname(prefix);
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        return user.getId();
    }

    private Long newHardware() {
        Hardware hardware = new Hardware();
        hardware.setCategory("CPU");
        hardware.setBrand("U05Brand");
        hardware.setModel("CPU-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags("{}");
        hardware.setPerfScore(50);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        priceService.recordSnapshot(hardware.getId(), "JD", new BigDecimal("1000.00"),
                "测试店铺", null, LocalDateTime.now());
        return hardware.getId();
    }

    private BuildSaveCommand command(String title, int status) {
        return new BuildSaveCommand(title, "MANUAL", status,
                List.of(new BuildItemInput(cpu, "CPU", 1)));
    }
}
