package com.zjguide.service.price;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.price.dto.HardwarePriceView;
import com.zjguide.service.price.dto.PlatformPriceView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P01 报价快照与时效。真实连库（H2 + Flyway），事务回滚，不污染 V3 样本。
 */
@SpringBootTest
@Transactional
class PriceServiceTest {

    private static final BigDecimal FRESH_JD = new BigDecimal("1000.00");
    private static final BigDecimal FRESH_TB = new BigDecimal("980.00");
    private static final BigDecimal FRESH_PDD = new BigDecimal("960.00");

    @Autowired
    private PriceService priceService;

    @Autowired
    private HardwareMapper hardwareMapper;

    @Test
    void threeFreshPlatformsShouldAllBeFresh() {
        Long id = newHardware("TestBrand", "Fresh-Three", new BigDecimal("900.00"));
        record(id, "JD", FRESH_JD);
        record(id, "TAOBAO", FRESH_TB);
        record(id, "PDD", FRESH_PDD);

        HardwarePriceView view = priceService.viewPrices(id);

        assertEquals(3, view.platforms().size(), "三个平台槽位必须固定存在");
        assertEquals(PriceStatus.FRESH, viewOf(view, "JD").status());
        assertEquals(PriceStatus.FRESH, viewOf(view, "TAOBAO").status());
        assertEquals(PriceStatus.FRESH, viewOf(view, "PDD").status());
        assertEquals(0, FRESH_PDD.compareTo(view.lowestPrice()));
        assertEquals("PDD", view.lowestPlatform());
        assertEquals(PriceStatus.FRESH, view.lowestStatus());
    }

    @Test
    void missingPlatformShouldStayUnavailable() {
        Long id = newHardware("TestBrand", "Only-JD", new BigDecimal("900.00"));
        record(id, "JD", FRESH_JD);

        HardwarePriceView view = priceService.viewPrices(id);

        PlatformPriceView taobao = viewOf(view, "TAOBAO");
        assertEquals(PriceStatus.UNAVAILABLE, taobao.status());
        assertNull(taobao.price(), "缺报价不能返回 0，只能是 null");
        assertEquals("暂无报价", taobao.note());
        assertEquals("JD", view.lowestPlatform());
    }

    @Test
    void expiredSnapshotShouldFallBackToReferencePrice() {
        Long id = newHardware("TestBrand", "Expired-WithRef", new BigDecimal("800.00"));
        recordAt(id, "JD", FRESH_JD, LocalDateTime.now().minusHours(20));

        PlatformPriceView jd = viewOf(priceService.viewPrices(id), "JD");

        assertEquals(PriceStatus.REFERENCE_PRICE, jd.status());
        assertEquals(0, new BigDecimal("800.00").compareTo(jd.price()));
        assertNull(jd.shop(), "降级为参考价时不能保留平台店铺");
        assertNotNull(jd.fetchedAt(), "仍需给出上次采集时间供页面提示");
    }

    @Test
    void expiredWithoutReferencePriceShouldBeUnavailable() {
        Long id = newHardware("TestBrand", "Expired-NoRef", null);
        recordAt(id, "JD", FRESH_JD, LocalDateTime.now().minusHours(20));

        HardwarePriceView view = priceService.viewPrices(id);
        PlatformPriceView jd = viewOf(view, "JD");

        assertEquals(PriceStatus.UNAVAILABLE, jd.status());
        assertNull(jd.price(), "没有参考价时不能编一个价格");
        assertEquals("报价已过期且无参考价", jd.note());
        assertNull(view.lowestPrice(), "三平台都不可用时最低价为 null，不能是 0");
    }

    @Test
    void expiryShouldBeJudgedPerPlatform() {
        Long id = newHardware("TestBrand", "Mixed-Expiry", new BigDecimal("700.00"));
        record(id, "JD", FRESH_JD);
        recordAt(id, "TAOBAO", FRESH_TB, LocalDateTime.now().minusHours(20));

        HardwarePriceView view = priceService.viewPrices(id);

        assertEquals(PriceStatus.FRESH, viewOf(view, "JD").status(), "京东未过期，不受淘宝影响");
        assertEquals(PriceStatus.REFERENCE_PRICE, viewOf(view, "TAOBAO").status());
        assertEquals(0, new BigDecimal("700.00").compareTo(viewOf(view, "TAOBAO").price()));
        assertEquals("TAOBAO", view.lowestPlatform(), "参考价 700 也参与最低价比较，低于京东 1000");
        assertEquals(PriceStatus.REFERENCE_PRICE, view.lowestStatus(), "最低价来自参考价时必须标出，不能冒充平台价");
    }

    @Test
    void noQuoteShouldReturnThreeUnavailableSlots() {
        Long id = newHardware("TestBrand", "No-Quote", new BigDecimal("500.00"));

        HardwarePriceView view = priceService.viewPrices(id);

        assertEquals(3, view.platforms().size());
        view.platforms().forEach(slot -> {
            assertEquals(PriceStatus.UNAVAILABLE, slot.status());
            assertNull(slot.price());
        });
        assertNull(view.lowestPrice());
        assertNull(view.lowestPlatform());
    }

    @Test
    void lowestPriceTieShouldPreferJd() {
        Long id = newHardware("TestBrand", "Tie-Price", null);
        record(id, "JD", new BigDecimal("888.00"));
        record(id, "TAOBAO", new BigDecimal("888.00"));
        record(id, "PDD", new BigDecimal("888.00"));

        HardwarePriceView view = priceService.viewPrices(id);

        assertEquals("JD", view.lowestPlatform(), "并列时按 JD > TAOBAO > PDD 取值");
    }

    @Test
    void latestSnapshotShouldWin() {
        Long id = newHardware("TestBrand", "Two-Snapshots", null);
        recordAt(id, "JD", new BigDecimal("1200.00"), LocalDateTime.now().minusHours(20));
        record(id, "JD", new BigDecimal("1100.00"));

        PlatformPriceView jd = viewOf(priceService.viewPrices(id), "JD");

        assertEquals(PriceStatus.FRESH, jd.status());
        assertEquals(0, new BigDecimal("1100.00").compareTo(jd.price()), "同平台取 fetched_at 最新的一条");
    }

    @Test
    void recordSnapshotShouldComputeExpiryFromConfiguredHours() {
        Long id = newHardware("TestBrand", "Writer-Check", null);
        LocalDateTime fetchedAt = LocalDateTime.of(2026, 12, 16, 9, 0);

        Price snapshot = priceService.recordSnapshot(id, "JD", new BigDecimal("1234.56"),
                "测试店铺", "https://example.com", fetchedAt);

        assertNotNull(snapshot.getId());
        assertEquals(fetchedAt, snapshot.getFetchedAt());
        assertEquals(fetchedAt.plusHours(6), snapshot.getExpiresAt(), "默认有效期 6 小时");
    }

    @Test
    void recordSnapshotShouldRejectInvalidInput() {
        Long id = newHardware("TestBrand", "Writer-Reject", null);

        BusinessException badPlatform = assertThrows(BusinessException.class,
                () -> priceService.recordSnapshot(id, "SUNING", new BigDecimal("100"), null, null, null));
        assertEquals(ErrorCode.BAD_REQUEST, badPlatform.getCode());

        BusinessException zeroPrice = assertThrows(BusinessException.class,
                () -> priceService.recordSnapshot(id, "JD", BigDecimal.ZERO, null, null, null));
        assertEquals(ErrorCode.BAD_REQUEST, zeroPrice.getCode());

        BusinessException noHardware = assertThrows(BusinessException.class,
                () -> priceService.recordSnapshot(999_999L, "JD", new BigDecimal("100"), null, null, null));
        assertEquals(ErrorCode.NOT_FOUND, noHardware.getCode());
    }

    @Test
    void unknownHardwareShouldThrowNotFound() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> priceService.viewPrices(999_999L));
        assertEquals(ErrorCode.NOT_FOUND, ex.getCode());
    }

    private Long newHardware(String brand, String model, BigDecimal refPrice) {
        Hardware hardware = new Hardware();
        hardware.setCategory("GPU");
        hardware.setBrand(brand);
        hardware.setModel(model);
        hardware.setParams("{}");
        hardware.setCompatTags("{}");
        hardware.setPerfScore(50);
        hardware.setRefPrice(refPrice);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        assertNotNull(hardware.getId());
        assertTrue(hardware.getId() > 0);
        return hardware.getId();
    }

    private void record(Long hardwareId, String platform, BigDecimal amount) {
        priceService.recordSnapshot(hardwareId, platform, amount, "测试店铺", null, LocalDateTime.now());
    }

    private void recordAt(Long hardwareId, String platform, BigDecimal amount, LocalDateTime fetchedAt) {
        priceService.recordSnapshot(hardwareId, platform, amount, "测试店铺", null, fetchedAt);
    }

    private PlatformPriceView viewOf(HardwarePriceView view, String platform) {
        List<PlatformPriceView> platforms = view.platforms();
        return platforms.stream()
                .filter(slot -> platform.equals(slot.platform()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少平台槽位：" + platform));
    }
}
