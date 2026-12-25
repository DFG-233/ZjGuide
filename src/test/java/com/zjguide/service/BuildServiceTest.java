package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.entity.Favorite;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.FavoriteMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.dto.BuildDetail;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildSaveCommand;
import com.zjguide.service.dto.BuildSummary;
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
 * B03 方案能力服务层测试：写事务、权限、计价快照与兼容拦截。
 */
@SpringBootTest
@Transactional
class BuildServiceTest {

    @Autowired
    private BuildService buildService;
    @Autowired
    private BuildMapper buildMapper;
    @Autowired
    private BuildItemMapper buildItemMapper;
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

    private Long userA;
    private Long userB;

    @BeforeEach
    void setUp() {
        userA = newUser("b03a");
        userB = newUser("b03b");
        loginAs(userA);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void createShouldPersistPriceSnapshotAndShareCode() {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\"}", "1000.00");

        BuildDetail detail = buildService.create(
                command("主力机", 0, item(cpu, "CPU", 1)));

        assertNotNull(detail.id());
        assertNotNull(detail.shareCode());
        assertEquals(12, detail.shareCode().length());
        assertEquals(new BigDecimal("1000.00"), detail.totalPrice());
        assertEquals(1, detail.items().size());
        assertEquals(new BigDecimal("1000.00"), detail.items().get(0).unitPrice());
        assertEquals("JD", detail.items().get(0).platform());
        assertFalse(detail.compatResults().isEmpty());

        Build row = buildMapper.selectById(detail.id());
        assertEquals(userA, row.getUserId());
        assertEquals("MANUAL", row.getSource());
        assertEquals(0, row.getStatus());
        assertEquals(detail.shareCode(), row.getShareCode());

        List<BuildItem> items = buildItemMapper.selectList(
                new LambdaQueryWrapper<BuildItem>().eq(BuildItem::getBuildId, detail.id()));
        assertEquals(1, items.size());
        assertEquals(cpu, items.get(0).getHardwareId());
        assertEquals(new BigDecimal("1000.00"), items.get(0).getUnitPrice());
    }

    @Test
    void updateShouldReplaceItemsAndPreserveShareCode() {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\"}", "1000.00");
        Long gpu = newHardware("GPU", "{}", "2500.00");
        BuildDetail created = buildService.create(
                command("旧方案", 0, item(cpu, "CPU", 1)));

        BuildDetail updated = buildService.update(created.id(),
                command("新方案", 1, item(gpu, "GPU", 1)));

        assertEquals(created.shareCode(), updated.shareCode());
        assertEquals("新方案", updated.title());
        assertEquals(1, updated.status());
        assertEquals(new BigDecimal("2500.00"), updated.totalPrice());

        List<BuildItem> items = buildItemMapper.selectList(
                new LambdaQueryWrapper<BuildItem>().eq(BuildItem::getBuildId, created.id()));
        assertEquals(1, items.size());
        assertEquals(gpu, items.get(0).getHardwareId());
        assertEquals("GPU", items.get(0).getCategory());
    }

    @Test
    void deleteShouldRemoveBuildItemsAndFavoriteReferences() {
        Long cpu = newHardware("CPU", "{}", "1000.00");
        BuildDetail created = buildService.create(
                command("待删除", 0, item(cpu, "CPU", 1)));
        Favorite favorite = new Favorite();
        favorite.setUserId(userA);
        favorite.setBuildId(created.id());
        favoriteMapper.insert(favorite);

        buildService.delete(created.id());

        assertEquals(0, buildMapper.selectCount(
                new LambdaQueryWrapper<Build>().eq(Build::getId, created.id())));
        assertEquals(0, buildItemMapper.selectCount(
                new LambdaQueryWrapper<BuildItem>().eq(BuildItem::getBuildId, created.id())));
        assertEquals(0, favoriteMapper.selectCount(
                new LambdaQueryWrapper<Favorite>().eq(Favorite::getBuildId, created.id())));
    }

    @Test
    void otherUserCannotReadEditOrDelete() {
        Long cpu = newHardware("CPU", "{}", "1000.00");
        BuildDetail created = buildService.create(
                command("A 的方案", 0, item(cpu, "CPU", 1)));
        loginAs(userB);

        BusinessException read = assertThrows(BusinessException.class,
                () -> buildService.getMine(created.id()));
        assertEquals(ErrorCode.FORBIDDEN, read.getCode());
        assertEquals(ErrorCode.FORBIDDEN, assertThrows(BusinessException.class,
                () -> buildService.update(created.id(),
                        command("篡改", 0, item(cpu, "CPU", 1)))).getCode());
        assertEquals(ErrorCode.FORBIDDEN, assertThrows(BusinessException.class,
                () -> buildService.delete(created.id())).getCode());
    }

    @Test
    void listMineShouldOnlyReturnCurrentUserBuilds() {
        Long cpu = newHardware("CPU", "{}", "1000.00");
        buildService.create(command("A 的方案", 0, item(cpu, "CPU", 1)));
        loginAs(userB);
        buildService.create(command("B 的方案", 0, item(cpu, "CPU", 1)));

        List<BuildSummary> summaries = buildService.listMine();
        assertEquals(1, summaries.size());
        assertEquals("B 的方案", summaries.get(0).title());
    }

    @Test
    void blockedCompatibilityShouldRejectSave() {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "1000.00");
        Long board = newHardware("MOTHERBOARD",
                "{\"socket\":\"LGA1700\",\"memoryType\":\"DDR4\",\"formFactor\":\"MATX\",\"m2Slots\":2}",
                "800.00");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> buildService.create(command("冲突方案", 0,
                        item(cpu, "CPU", 1), item(board, "MOTHERBOARD", 1))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
        assertTrue(ex.getMessage().contains("不兼容"));
        assertEquals(0, buildMapper.selectCount(new LambdaQueryWrapper<Build>()
                .isNotNull(Build::getUserId)));
    }

    @Test
    void missingPriceShouldRejectSave() {
        Long cpu = newHardware("CPU", "{}", null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> buildService.create(command("缺价方案", 0, item(cpu, "CPU", 1))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
        assertTrue(ex.getMessage().contains("缺价"));
        assertTrue(ex.getMessage().contains("替换为有报价的型号"));
        assertEquals(0, buildMapper.selectCount(new LambdaQueryWrapper<Build>()
                .isNotNull(Build::getUserId)));
    }

    @Test
    void duplicateHardwareOrSlotShouldRejectSave() {
        Long cpu = newHardware("CPU", "{}", "1000.00");

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildService.create(command("重复槽位", 0,
                        item(cpu, "CPU", 1), item(cpu, "GPU", 1)))).getCode());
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

    private void loginAs(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, userId);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private Long newHardware(String category, String compatTags, String price) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("TestBrand");
        hardware.setModel(category + "-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(50);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        if (price != null) {
            priceService.recordSnapshot(hardware.getId(), "JD", new BigDecimal(price),
                    "测试店铺", null, LocalDateTime.now());
        }
        return hardware.getId();
    }

    private BuildItemInput item(Long hardwareId, String category, Integer qty) {
        return new BuildItemInput(hardwareId, category, qty);
    }

    private BuildSaveCommand command(String title, Integer status, BuildItemInput... items) {
        return new BuildSaveCommand(title, "MANUAL", status, List.of(items));
    }
}
