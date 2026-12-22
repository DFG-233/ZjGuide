package com.zjguide.web.admin;

import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.domain.mapper.PriceMapper;
import com.zjguide.service.inspection.DataInspectionService;
import com.zjguide.service.inspection.dto.InspectionReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 数据巡检（X03 / FR-AD-10）：权限、四项判定、阈值边界、页面渲染。
 *
 * <p>真实连库（H2 + Flyway），{@code @Transactional} 回滚；异常价与阻断方案用例自建数据，
 * 避免依赖种子数据的价格分布。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DataInspectionApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private DataInspectionService inspectionService;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceMapper priceMapper;
    @Autowired
    private BuildMapper buildMapper;
    @Autowired
    private BuildItemMapper buildItemMapper;

    private MockHttpSession userSession;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        AppUser normal = newUser("x03user", "USER");
        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, normal.getId());
        AppUser admin = newUser("x03admin", "ADMIN");
        adminSession = new MockHttpSession();
        adminSession.setAttribute(SessionKeys.LOGIN_USER_ID, admin.getId());
    }

    @Test
    void anonymousShouldGet401() throws Exception {
        mockMvc.perform(get("/admin/api/inspection/report"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void normalUserShouldGet403() throws Exception {
        mockMvc.perform(get("/admin/api/inspection/report").session(userSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminShouldGetReportWithFiveOrphanChecks() throws Exception {
        mockMvc.perform(get("/admin/api/inspection/report").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.checkedAt").exists())
                .andExpect(jsonPath("$.data.orphanRefs.length()").value(5))
                .andExpect(jsonPath("$.data.orphanTotal").value(0))
                .andExpect(jsonPath("$.data.abnormalThresholdPercent").value(50))
                // 种子报价 V3 11 条 + V6 8 条，全部已过期
                .andExpect(jsonPath("$.data.expiredPrices.total").value(19))
                .andExpect(jsonPath("$.data.expiredPrices.samples.length()").value(10))
                // 20 套 PRESET 均 0 阻断
                .andExpect(jsonPath("$.data.buildsChecked").value(20))
                .andExpect(jsonPath("$.data.blockedBuildCount").value(0));
    }

    @Test
    void expiredCountShouldFollowExpiryTime() {
        int before = inspectionService.inspect().expiredPrices().total();

        Long hardwareId = newHardware("1999.00", "{}");
        snapshot(hardwareId, "JD", "1999.00", LocalDateTime.now().minusDays(1));

        assertEquals(before + 1, inspectionService.inspect().expiredPrices().total(),
                "过期快照应计入过期报价");

        snapshot(hardwareId, "TAOBAO", "1999.00", LocalDateTime.now());
        assertEquals(before + 1, inspectionService.inspect().expiredPrices().total(),
                "未过期快照不应计入过期报价");
    }

    @Test
    void abnormalThresholdShouldBeExclusiveAtFiftyPercent() {
        Long hardwareId = newHardware("1000.00", "{}");
        // 正好 +50% / -50%：不上报
        snapshot(hardwareId, "JD", "1500.00", LocalDateTime.now());
        // +50.1% 与 -50.1%：上报
        snapshot(hardwareId, "TAOBAO", "1501.00", LocalDateTime.now());
        snapshot(hardwareId, "PDD", "499.00", LocalDateTime.now());

        List<InspectionReport.AbnormalPrice> rows = inspectionService.inspect().abnormalPrices().stream()
                .filter(row -> row.hardwareId().equals(hardwareId))
                .toList();

        assertEquals(2, rows.size());
        assertEquals(Set.of("TAOBAO", "PDD"),
                rows.stream().map(InspectionReport.AbnormalPrice::platform)
                        .collect(Collectors.toSet()));
        Map<String, BigDecimal> deviationByPlatform = rows.stream().collect(Collectors.toMap(
                InspectionReport.AbnormalPrice::platform,
                InspectionReport.AbnormalPrice::deviationPercent));
        assertEquals(new BigDecimal("50.1"), deviationByPlatform.get("TAOBAO"));
        assertEquals(new BigDecimal("-50.1"), deviationByPlatform.get("PDD"));
    }

    @Test
    void hardwareWithoutRefPriceShouldBeSkipped() {
        Long hardwareId = newHardware(null, "{}");
        snapshot(hardwareId, "JD", "999999.00", LocalDateTime.now());

        assertFalse(inspectionService.inspect().abnormalPrices().stream()
                        .anyMatch(row -> row.hardwareId().equals(hardwareId)),
                "没有参考价的型号不应被判定为异常价格");
    }

    @Test
    void blockedBuildShouldBeReported() {
        Long cpu = newHardware("1000.00", "{\"socket\":\"AM5\"}");
        Long board = newHardware("MOTHERBOARD", "800.00",
                "{\"socket\":\"LGA1700\",\"memoryType\":\"DDR4\",\"formFactor\":\"ATX\",\"m2Slots\":2}");
        Long buildId = newBuild("X03 阻断方案", List.of(
                item(cpu, "CPU"), item(board, "MOTHERBOARD")));

        InspectionReport report = inspectionService.inspect();

        assertTrue(report.blockedBuildCount() >= 1);
        InspectionReport.BlockedBuild row = report.blockedBuilds().stream()
                .filter(build -> build.buildId().equals(buildId))
                .findFirst()
                .orElseThrow();
        assertTrue(row.messages().stream().anyMatch(message -> message.contains("FR-CP-01")),
                "应命中插槽规则 FR-CP-01：" + row.messages());
        assertFalse(report.healthy());
    }

    @Test
    void emptyBuildShouldBeReportedWithoutThrowing() {
        Long buildId = newBuild("X03 空方案", List.of());

        InspectionReport.BlockedBuild row = inspectionService.inspect().blockedBuilds().stream()
                .filter(build -> build.buildId().equals(buildId))
                .findFirst()
                .orElseThrow();

        assertEquals(List.of("方案明细为空"), row.messages());
    }

    @Test
    void offlineHardwareBuildShouldBeReportedAsIllegal() {
        Long cpu = newHardware("1000.00", "{\"socket\":\"AM5\"}");
        Hardware hardware = hardwareMapper.selectById(cpu);
        hardware.setStatus(0);
        hardwareMapper.updateById(hardware);
        Long buildId = newBuild("X03 下架硬件方案", List.of(item(cpu, "CPU")));

        InspectionReport.BlockedBuild row = inspectionService.inspect().blockedBuilds().stream()
                .filter(build -> build.buildId().equals(buildId))
                .findFirst()
                .orElseThrow();

        assertTrue(row.messages().get(0).startsWith("数据不合法"));
        assertTrue(row.messages().get(0).contains("下架"));
    }

    @Test
    void healthyShouldTurnFalseWhenAbnormalPriceAppears() {
        Long hardwareId = newHardware("1000.00", "{}");
        snapshot(hardwareId, "JD", "100000.00", LocalDateTime.now());

        assertFalse(inspectionService.inspect().healthy());
    }

    @Test
    void adminShouldOpenInspectionPage() throws Exception {
        mockMvc.perform(get("/admin/inspection").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("数据巡检")))
                .andExpect(content().string(containsString("孤儿引用")))
                .andExpect(content().string(containsString("异常价格")))
                .andExpect(content().string(containsString("不可攒机的配件组合")))
                .andExpect(content().string(containsString("只读巡检")));
    }

    @Test
    void guestShouldBeRedirectedToLoginForInspectionPage() throws Exception {
        mockMvc.perform(get("/admin/inspection"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/login?returnUrl=")));
    }

    @Test
    void normalUserShouldGet403ForInspectionPage() throws Exception {
        mockMvc.perform(get("/admin/inspection").session(userSession))
                .andExpect(status().isForbidden());
    }

    private AppUser newUser(String prefix, String role) {
        AppUser user = new AppUser();
        user.setUsername(prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname(prefix);
        user.setRole(role);
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    private Long newHardware(String refPrice, String compatTags) {
        return newHardware("CPU", refPrice, compatTags);
    }

    private Long newHardware(String category, String refPrice, String compatTags) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("X03 测试品牌 " + System.nanoTime());
        hardware.setModel("X03-" + UUID.randomUUID().toString().substring(0, 8));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(50);
        hardware.setRefPrice(refPrice == null ? null : new BigDecimal(refPrice));
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        return hardware.getId();
    }

    private void snapshot(Long hardwareId, String platform, String amount, LocalDateTime fetchedAt) {
        Price price = new Price();
        price.setHardwareId(hardwareId);
        price.setPlatform(platform);
        price.setPrice(new BigDecimal(amount));
        price.setShop("X03 测试店铺");
        price.setFetchedAt(fetchedAt);
        price.setExpiresAt(fetchedAt.plusHours(6));
        priceMapper.insert(price);
    }

    private Long newBuild(String title, List<BuildItem> items) {
        Build build = new Build();
        build.setUserId(null);
        build.setTitle(title);
        build.setSource("MANUAL");
        build.setTotalPrice(BigDecimal.ZERO);
        build.setStatus(1);
        build.setShareCode(Build.newShareCode());
        build.setCreatedAt(LocalDateTime.now());
        build.setUpdatedAt(LocalDateTime.now());
        buildMapper.insert(build);

        for (BuildItem item : items) {
            item.setBuildId(build.getId());
            buildItemMapper.insert(item);
        }
        return build.getId();
    }

    private BuildItem item(Long hardwareId, String category) {
        BuildItem row = new BuildItem();
        row.setHardwareId(hardwareId);
        row.setCategory(category);
        row.setQty(1);
        row.setUnitPrice(new BigDecimal("1000.00"));
        row.setPlatform("JD");
        return row;
    }
}
