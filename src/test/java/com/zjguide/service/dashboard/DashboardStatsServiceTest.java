package com.zjguide.service.dashboard;

import com.zjguide.domain.entity.AiCallLog;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.AiCallLogMapper;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.dashboard.dto.DashboardStats;
import com.zjguide.service.price.PriceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** X01 仪表盘聚合统计测试。 */
@SpringBootTest
@Transactional
class DashboardStatsServiceTest {

    @Autowired
    private DashboardStatsService service;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private BuildMapper buildMapper;
    @Autowired
    private BuildItemMapper buildItemMapper;
    @Autowired
    private AiCallLogMapper aiCallLogMapper;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private PriceService priceService;

    private Long userId;

    @BeforeEach
    void setUp() {
        AppUser u = new AppUser();
        u.setUsername("x01-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        u.setPasswordHash("x");
        u.setNickname("x01");
        u.setRole("USER");
        u.setStatus(1);
        userMapper.insert(u);
        userId = u.getId();
    }

    @Test
    void emptyDataShouldNotThrow() {
        DashboardStats stats = service.load();
        assertNotNull(stats);
        assertNotNull(stats.hardware());
        assertEquals(9, stats.hardware().categories().size(), "九个类目固定返回");
        assertTrue(stats.tokenCostYuan().compareTo(BigDecimal.ZERO) >= 0);
    }

    @Test
    void hardwareCountShouldOnlyIncludeOnSale() {
        long before = service.load().hardware().totalOnSale();
        newHardware("CPU", 1);
        newHardware("CPU", 1);
        newHardware("GPU", 0);

        DashboardStats stats = service.load();

        assertEquals(before + 2, stats.hardware().totalOnSale());
    }

    @Test
    void buildCountShouldExcludePreset() {
        long beforeTotal = service.load().builds().total();
        long beforePreset = service.load().builds().presetCount();
        build("MANUAL", 0);
        build("AI", 1);
        build("PRESET", 1);

        DashboardStats stats = service.load();

        assertEquals(beforeTotal + 2, stats.builds().total(), "PRESET 不计入方案数");
        assertEquals(beforePreset + 1, stats.builds().presetCount());
    }

    @Test
    void aiStatsAndTokenCostShouldBeComputed() {
        aiLog(userId, "SUCCESS", 100, 200);
        aiLog(userId, "FALLBACK", 300, 400);

        DashboardStats stats = service.load();

        assertEquals(2, stats.ai().getTotal());
        assertEquals(1, stats.ai().getSuccessCount());
        assertEquals(0.5, stats.ai().getSuccessRate());
        assertTrue(stats.ai().getTotalTokens() >= 400);
        assertTrue(stats.tokenCostYuan().compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void priceCoverageShouldCountFreshAndReferencePrice() {
        Long fresh = newHardware("CPU", 1);
        priceService.recordSnapshot(fresh, "JD", new BigDecimal("1000.00"), "店", null, LocalDateTime.now());
        Long ref = newHardware("GPU", 1);
        Hardware refHw = hardwareMapper.selectById(ref);
        refHw.setRefPrice(new BigDecimal("2000.00"));
        hardwareMapper.updateById(refHw);
        newHardware("RAM", 1);

        DashboardStats stats = service.load();

        assertTrue(stats.priceCoverage().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(stats.priceCoverage().compareTo(BigDecimal.ONE) <= 0);
    }

    @Test
    void topPartsShouldBeOrderedByUsage() {
        Long hot = newHardware("CPU", 1);
        Long cold = newHardware("GPU", 1);
        Long b1 = build("MANUAL", 0);
        Long b2 = build("MANUAL", 0);
        buildItem(b1, hot, "CPU", 1);
        buildItem(b2, hot, "CPU", 1);
        buildItem(b1, cold, "GPU", 1);

        DashboardStats stats = service.load();

        assertTrue(stats.topParts().size() <= 10);
        assertTrue(stats.topParts().get(0).usedCount() >= stats.topParts().get(stats.topParts().size() - 1).usedCount());
        assertEquals(hot, stats.topParts().get(0).hardwareId());
    }

    private Long newHardware(String category, int status) {
        Hardware h = new Hardware();
        h.setCategory(category);
        h.setBrand("X01Brand");
        h.setModel(category + "-" + UUID.randomUUID().toString().substring(0, 6));
        h.setParams("{}");
        h.setCompatTags("{}");
        h.setPerfScore(50);
        h.setStatus(status);
        hardwareMapper.insert(h);
        return h.getId();
    }

    private Long build(String source, int status) {
        Build b = new Build();
        b.setUserId(userId);
        b.setTitle("X01 方案");
        b.setSource(source);
        b.setStatus(status);
        b.setTotalPrice(new BigDecimal("1000.00"));
        b.setShareCode(Build.newShareCode());
        buildMapper.insert(b);
        return b.getId();
    }

    private void buildItem(Long buildId, Long hardwareId, String category, int qty) {
        BuildItem item = new BuildItem();
        item.setBuildId(buildId);
        item.setHardwareId(hardwareId);
        item.setCategory(category);
        item.setQty(qty);
        item.setUnitPrice(new BigDecimal("1000.00"));
        item.setPlatform("JD");
        buildItemMapper.insert(item);
    }

    private void aiLog(Long userId, String status, Integer tokens, Integer latency) {
        AiCallLog log = new AiCallLog();
    log.setUserId(userId);
        log.setRequestText("5000办公");
        log.setModel("m");
        log.setTokens(tokens);
        log.setLatencyMs(latency);
        log.setStatus(status);
        log.setCreatedAt(LocalDateTime.now());
        aiCallLogMapper.insert(log);
    }
}
