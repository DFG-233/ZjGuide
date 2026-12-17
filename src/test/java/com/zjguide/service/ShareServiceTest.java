package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.dto.BuildDetail;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildSaveCommand;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * B04 服务层测试：游客按分享码浏览的可见范围（仅公开方案可读）。
 */
@SpringBootTest
@Transactional
class ShareServiceTest {

    @Autowired
    private BuildService buildService;
    @Autowired
    private BuildMapper buildMapper;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceService priceService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long userId;
    private Long cpu;

    @BeforeEach
    void setUp() {
        userId = newUser();
        loginAs(userId);
        cpu = newHardware("CPU", "{}", "1000.00");
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void publicBuildShouldBeReadableByShareCode() {
        BuildDetail created = buildService.create(command("公开方案", 1, item(cpu, "CPU", 1)));

        BuildDetail shared = buildService.getSharedByCode(created.shareCode());

        assertEquals(created.id(), shared.id());
        assertEquals(created.title(), shared.title());
        assertEquals(created.shareCode(), shared.shareCode());
        assertEquals(created.totalPrice(), shared.totalPrice());
        assertNotNull(shared.items());
        assertEquals(1, shared.items().size());
    }

    @Test
    void draftBuildShouldNotBeReadable() {
        BuildDetail created = buildService.create(command("草稿方案", 0, item(cpu, "CPU", 1)));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> buildService.getSharedByCode(created.shareCode()));
        assertEquals(ErrorCode.NOT_FOUND, ex.getCode());
    }

    @Test
    void offlineBuildShouldNotBeReadable() {
        BuildDetail created = buildService.create(command("待下架", 1, item(cpu, "CPU", 1)));
        Build row = buildMapper.selectById(created.id());
        row.setStatus(2);
        buildMapper.updateById(row);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> buildService.getSharedByCode(created.shareCode()));
        assertEquals(ErrorCode.NOT_FOUND, ex.getCode());
    }

    @Test
    void blankOrUnknownCodeShouldReturnNotFound() {
        assertEquals(ErrorCode.NOT_FOUND,
                assertThrows(BusinessException.class, () -> buildService.getSharedByCode(null)).getCode());
        assertEquals(ErrorCode.NOT_FOUND,
                assertThrows(BusinessException.class, () -> buildService.getSharedByCode("   ")).getCode());
        assertEquals(ErrorCode.NOT_FOUND,
                assertThrows(BusinessException.class,
                        () -> buildService.getSharedByCode("nonesuchcode")).getCode());
    }

    @Test
    void shareCodeWithSurroundingSpaceShouldStillResolve() {
        BuildDetail created = buildService.create(command("公开方案", 1, item(cpu, "CPU", 1)));

        BuildDetail shared = buildService.getSharedByCode("  " + created.shareCode() + "  ");

        assertEquals(created.id(), shared.id());
    }

    @Test
    void cachedPriceSnapshotShouldBeShownNotLivePrice() {
        BuildDetail created = buildService.create(command("快照方案", 1, item(cpu, "CPU", 1)));
        // 改动实时价，浏览接口仍应展示保存时的单价快照
        priceService.recordSnapshot(cpu, "JD", new BigDecimal("8888.00"),
                "测试店铺", null, LocalDateTime.now());

        BuildDetail shared = buildService.getSharedByCode(created.shareCode());

        assertEquals(new BigDecimal("1000.00"), shared.items().get(0).unitPrice());
    }

    private Long newUser() {
        AppUser user = new AppUser();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        user.setUsername("b04-" + suffix);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("b04");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        return user.getId();
    }

    private void loginAs(Long id) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, id);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private Long newHardware(String category, String compatTags, String price) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("B04Brand");
        hardware.setModel(category + "-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(50);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        priceService.recordSnapshot(hardware.getId(), "JD", new BigDecimal(price),
                "测试店铺", null, LocalDateTime.now());
        return hardware.getId();
    }

    private BuildItemInput item(Long hardwareId, String category, Integer qty) {
        return new BuildItemInput(hardwareId, category, qty);
    }

    private BuildSaveCommand command(String title, Integer status, BuildItemInput... items) {
        return new BuildSaveCommand(title, "MANUAL", status, List.of(items));
    }
}
