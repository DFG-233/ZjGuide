package com.zjguide.service.hardware;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.hardware.dto.HardwareDetail;
import com.zjguide.service.hardware.dto.PlatformPriceRow;
import com.zjguide.service.hardware.dto.SpecRow;
import com.zjguide.service.price.PriceService;
import com.zjguide.service.price.PriceStatus;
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
 * H04 详情页。真实连库（H2 + Flyway），事务回滚。
 *
 * <p>样本口径：V3 的 2026-12-09 报价已过期，有 ref_price 的型号降级为参考价，其余为「暂无报价」。</p>
 */
@SpringBootTest
@Transactional
class HardwareDetailServiceTest {

    @Autowired
    private HardwareDetailService hardwareDetailService;

    @Autowired
    private HardwareMapper hardwareMapper;

    @Autowired
    private PriceService priceService;

    @Test
    void cpuParamTableShouldFollowDictionaryOrderAndUnits() {
        HardwareDetail detail = hardwareDetailService.detail(1L);

        assertEquals("处理器", detail.categoryLabel());
        assertEquals(List.of("核心数", "线程数", "基础频率"), labelsOf(detail.params()));
        assertEquals(List.of("8 核", "16 线程", "4.0 GHz"), valuesOf(detail.params()));
    }

    @Test
    void missingCompatKeyShouldShowUnknown() {
        HardwareDetail detail = hardwareDetailService.detail(4L);

        assertEquals("AM4", rowOf(detail.compatTags(), "插槽").value());
        assertEquals("未知", rowOf(detail.compatTags(), "热设计功耗").value());
    }

    @Test
    void gpuCompatTagsShouldCarryUnits() {
        HardwareDetail detail = hardwareDetailService.detail(12L);

        assertEquals("231 mm", rowOf(detail.compatTags(), "显卡长度").value());
        assertEquals("145 W", rowOf(detail.compatTags(), "热设计功耗").value());
        assertEquals("1 个", rowOf(detail.compatTags(), "8pin 供电").value());
        assertEquals("RTX 5060", rowOf(detail.params(), "核心型号").value());
    }

    @Test
    void platformSlotsShouldStayFixedWithReferencePriceAndUnavailable() {
        HardwareDetail detail = hardwareDetailService.detail(12L);

        assertEquals(3, detail.platforms().size());
        assertEquals(List.of("JD", "TAOBAO", "PDD"),
                detail.platforms().stream().map(PlatformPriceRow::platform).toList());

        PlatformPriceRow jd = detail.platforms().get(0);
        assertEquals("京东", jd.platformLabel());
        assertEquals(PriceStatus.REFERENCE_PRICE, jd.status());
        assertEquals(0, new BigDecimal("2949.00").compareTo(jd.price()));
        assertNotNull(jd.note(), "参考价必须带提示");
        assertNotNull(jd.fetchedText());
        assertTrue(jd.fetchedText().endsWith("前采集"));

        PlatformPriceRow taobao = detail.platforms().get(1);
        assertEquals(PriceStatus.UNAVAILABLE, taobao.status());
        assertNull(taobao.price(), "无报价的平台不显示 0 元");
        assertEquals("暂无报价", taobao.note());

        assertEquals(0, new BigDecimal("2949.00").compareTo(detail.lowestPrice()));
        assertEquals("JD", detail.lowestPlatform());
    }

    @Test
    void relativeFetchedTextShouldDescribeAge() {
        Long fresh = newHardware("GPU", "{}", "{}", null, 1);
        record(fresh, LocalDateTime.now());
        assertEquals("刚刚采集", hardwareDetailService.detail(fresh).platforms().get(0).fetchedText());

        Long twoDaysAgo = newHardware("GPU", "{}", "{}", null, 1);
        record(twoDaysAgo, LocalDateTime.now().minusDays(2).minusMinutes(5));
        assertEquals("2 天前采集", hardwareDetailService.detail(twoDaysAgo).platforms().get(0).fetchedText());
    }

    @Test
    void arrayFieldsShouldBeJoined() {
        HardwareDetail caseDetail = hardwareDetailService.detail(20L);
        assertEquals("MATX、ITX", rowOf(caseDetail.compatTags(), "支持板型").value());

        HardwareDetail cooler = hardwareDetailService.detail(23L);
        assertEquals("LGA1851、LGA1700、LGA1200、AM5、AM4", rowOf(cooler.compatTags(), "支持插槽").value());
    }

    @Test
    void unknownKeyShouldAppendWithRawLabel() {
        Long id = newHardware("CPU", "{\"cores\":8,\"customKey\":\"x\"}", "{}", null, 1);

        List<SpecRow> rows = hardwareDetailService.detail(id).params();

        assertEquals(List.of("核心数", "线程数", "基础频率", "customKey"), labelsOf(rows));
        assertEquals("8 核", rowOf(rows, "核心数").value());
        assertEquals("未知", rowOf(rows, "线程数").value());
        assertEquals("x", rowOf(rows, "customKey").value());
    }

    @Test
    void blankParamsShouldShowUnknownWithoutError() {
        Long id = newHardware("CPU", null, null, null, 1);

        HardwareDetail detail = hardwareDetailService.detail(id);

        assertTrue(detail.params().stream().allMatch(row -> "未知".equals(row.value())));
        assertTrue(detail.compatTags().stream().allMatch(row -> "未知".equals(row.value())));
        assertEquals(3, detail.platforms().size(), "参数缺失不影响三平台槽位");
    }

    @Test
    void offlineHardwareShouldStillBeReadable() {
        Long id = newHardware("GPU", "{}", "{}", null, 0);

        HardwareDetail detail = hardwareDetailService.detail(id);

        assertEquals(0, detail.status(), "下架型号仍可打开，页面据此标「已下架」");
    }

    @Test
    void unknownHardwareShouldThrowNotFound() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> hardwareDetailService.detail(999_999L));
        assertEquals(ErrorCode.NOT_FOUND, ex.getCode());
    }

    private List<String> labelsOf(List<SpecRow> rows) {
        return rows.stream().map(SpecRow::label).toList();
    }

    private List<String> valuesOf(List<SpecRow> rows) {
        return rows.stream().map(SpecRow::value).toList();
    }

    private SpecRow rowOf(List<SpecRow> rows, String label) {
        return rows.stream()
                .filter(row -> label.equals(row.label()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少字段：" + label));
    }

    private Long newHardware(String category, String params, String compatTags,
                             BigDecimal refPrice, int status) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("DetailBrand");
        hardware.setModel("DETAIL-" + System.nanoTime());
        hardware.setParams(params);
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(50);
        hardware.setRefPrice(refPrice);
        hardware.setStatus(status);
        hardwareMapper.insert(hardware);
        return hardware.getId();
    }

    private void record(Long hardwareId, LocalDateTime fetchedAt) {
        priceService.recordSnapshot(hardwareId, "JD", new BigDecimal("1000.00"), "测试店铺", null, fetchedAt);
    }
}
