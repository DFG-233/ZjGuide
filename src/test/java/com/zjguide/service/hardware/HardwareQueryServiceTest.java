package com.zjguide.service.hardware;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.hardware.dto.CategorySummary;
import com.zjguide.service.hardware.dto.HardwareListItem;
import com.zjguide.service.hardware.dto.HardwarePageResult;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * H02 列表筛选分页。真实连库（H2 + Flyway），事务回滚，不污染 V3 样本。
 *
 * <p>样本口径（V3，2026-12-09 采集）：28 条全部在售；报价已过期，
 * 有 ref_price 的型号降级为参考价，其余为无价件。</p>
 */
@SpringBootTest
@Transactional
class HardwareQueryServiceTest {

    private static final int SEED_ON_SALE_TOTAL = 28;

    @Autowired
    private HardwareQueryService hardwareQueryService;

    @Autowired
    private HardwareMapper hardwareMapper;

    @Autowired
    private PriceService priceService;

    @Test
    void categorySummariesShouldCoverNineCategoriesInFixedOrder() {
        List<CategorySummary> summaries = hardwareQueryService.categorySummaries();

        assertEquals(9, summaries.size(), "九个类目固定全量返回");
        assertEquals("CPU", summaries.get(0).category());
        assertEquals("处理器", summaries.get(0).label());
        assertEquals(4, summaries.get(0).onSaleCount());
        assertEquals("MONITOR", summaries.get(8).category());
        assertEquals(SEED_ON_SALE_TOTAL,
                summaries.stream().mapToInt(CategorySummary::onSaleCount).sum());
    }

    @Test
    void defaultPagingShouldBeTwelvePerPage() {
        HardwarePageResult result = hardwareQueryService.list(null, null, null, null, null, null, null, null);

        assertEquals(1, result.page());
        assertEquals(HardwareQueryService.DEFAULT_PAGE_SIZE, result.size());
        assertEquals(12, result.items().size());
        assertEquals(SEED_ON_SALE_TOTAL, result.total());
        assertEquals(3, result.totalPages());
    }

    @Test
    void pageSizeShouldBeCappedAtFiftyAndFallBackToTwelve() {
        HardwarePageResult capped = hardwareQueryService.list(null, null, null, null, null, null, 1, 99);
        assertEquals(HardwareQueryService.MAX_PAGE_SIZE, capped.size());
        assertEquals(SEED_ON_SALE_TOTAL, capped.items().size());

        HardwarePageResult fallback = hardwareQueryService.list(null, null, null, null, null, null, 1, 0);
        assertEquals(HardwareQueryService.DEFAULT_PAGE_SIZE, fallback.size());
        assertEquals(12, fallback.items().size());
    }

    @Test
    void pageBeyondLastShouldReturnEmptyItemsButKeepTotal() {
        HardwarePageResult result = hardwareQueryService.list(null, null, null, null, null, null, 100, 12);

        assertTrue(result.items().isEmpty());
        assertEquals(SEED_ON_SALE_TOTAL, result.total());
        assertEquals(3, result.totalPages());
    }

    @Test
    void thirdPageShouldReturnRemainingItems() {
        HardwarePageResult result = hardwareQueryService.list(null, null, null, null, null, null, 3, 12);

        assertEquals(4, result.items().size());
        assertEquals(3, result.page());
    }

    @Test
    void shouldFilterByCategoryIgnoringCase() {
        HardwarePageResult result = hardwareQueryService.list("cpu", null, null, null, null, null, 1, 50);

        assertEquals(4, result.total());
        assertTrue(result.items().stream().allMatch(item -> "CPU".equals(item.category())));
        assertTrue(result.items().stream().allMatch(item -> item.price() == null),
                "CPU 样本没有报价也没有参考价，全部为无价件");
        assertEquals(PriceStatus.UNAVAILABLE, result.items().get(0).priceStatus());
        assertEquals("暂无报价", result.items().get(0).note());
    }

    @Test
    void shouldFilterByBrands() {
        HardwarePageResult amd = hardwareQueryService.list("CPU", List.of("AMD"), null, null, null, null, 1, 50);

        assertEquals(3, amd.total());
        assertTrue(amd.items().stream().allMatch(item -> "AMD".equals(item.brand())));

        HardwarePageResult blank = hardwareQueryService.list("CPU", List.of(" "), null, null, null, null, 1, 50);
        assertEquals(4, blank.total(), "空白品牌视为不限");
    }

    @Test
    void shouldFilterByPriceRangeInclusive() {
        // RAM 样本参考价：9=1899、10=999、11=419（报价已过期，全部按参考价）
        HardwarePageResult overFiveHundred = hardwareQueryService.list(
                "RAM", null, new BigDecimal("500"), null, null, null, 1, 50);
        assertEquals(2, overFiveHundred.total());
        assertTrue(overFiveHundred.items().stream().noneMatch(item -> item.id() == 11L));

        HardwarePageResult underFiveHundred = hardwareQueryService.list(
                "RAM", null, null, new BigDecimal("500"), null, null, 1, 50);
        assertEquals(1, underFiveHundred.total());
        assertEquals(11L, underFiveHundred.items().get(0).id());

        HardwarePageResult boundary = hardwareQueryService.list(
                "RAM", null, new BigDecimal("419"), new BigDecimal("419"), null, null, 1, 50);
        assertEquals(1, boundary.total(), "区间含边界");
    }

    @Test
    void shouldSortByPriceAscendingWithUnavailableLast() {
        HardwarePageResult result = hardwareQueryService.list("GPU", null, null, null, null, "price_asc", 1, 50);

        assertEquals(3, result.total());
        assertEquals(0, new BigDecimal("2949.00").compareTo(result.items().get(0).price()));
        assertNull(result.items().get(2).price(), "无价件排在最后，不插在中间");
        assertEquals(14L, result.items().get(2).id());
    }

    @Test
    void shouldSortByPriceDescendingWithUnavailableLast() {
        HardwarePageResult result = hardwareQueryService.list("GPU", null, null, null, null, "price_desc", 1, 50);

        assertEquals(0, new BigDecimal("4399.00").compareTo(result.items().get(0).price()));
        assertNull(result.items().get(2).price(), "价格降序时无价件同样沉底");
    }

    @Test
    void shouldBreakPriceTieByPlatformPriority() {
        Long jd = newHardware("GPU", "TieBrand", "Tie-JD", 50, null, 1);
        Long taobao = newHardware("GPU", "TieBrand", "Tie-TAOBAO", 50, null, 1);
        record(jd, "JD", "5000.00");
        record(taobao, "TAOBAO", "5000.00");

        HardwarePageResult result = hardwareQueryService.list("GPU", null, null, null, null, "price_asc", 1, 50);

        List<Long> ids = result.items().stream().map(HardwareListItem::id).toList();
        assertEquals(List.of(12L, 13L, jd, taobao, 14L), ids, "同价按 JD > TAOBAO > PDD，再按 ID");
    }

    @Test
    void shouldSortByPerfScore() {
        HardwarePageResult desc = hardwareQueryService.list("GPU", null, null, null, null, "perf_desc", 1, 50);
        assertEquals(List.of(13L, 12L, 14L), desc.items().stream().map(HardwareListItem::id).toList());

        HardwarePageResult asc = hardwareQueryService.list("GPU", null, null, null, null, "perf_asc", 1, 50);
        assertEquals(List.of(14L, 12L, 13L), asc.items().stream().map(HardwareListItem::id).toList());
    }

    @Test
    void shouldPutNullPerfScoreLast() {
        Long noScore = newHardware("GPU", "PerfBrand", "Perf-NULL", null, null, 1);

        HardwarePageResult desc = hardwareQueryService.list("GPU", null, null, null, null, "perf_desc", 1, 50);
        assertEquals(noScore, desc.items().get(desc.items().size() - 1).id());

        HardwarePageResult asc = hardwareQueryService.list("GPU", null, null, null, null, "perf_asc", 1, 50);
        assertEquals(noScore, asc.items().get(asc.items().size() - 1).id());
    }

    @Test
    void newHardwareShouldAppearImmediatelyAndIncreaseCategoryCount() {
        int before = countOf("MONITOR");
        Long id = newHardware("MONITOR", "NewBrand", "New-Monitor", 50, null, 1);

        assertEquals(before + 1, countOf("MONITOR"), "首页该类数量 +1");
        HardwarePageResult result = hardwareQueryService.list("MONITOR", null, null, null, null, null, 1, 50);
        assertTrue(result.items().stream().anyMatch(item -> id.equals(item.id())), "新增型号立即可见");
        assertEquals(before + 1, result.total());
    }

    @Test
    void appendedQuoteShouldChangePriceImmediately() {
        Long id = newHardware("CPU", "QuoteBrand", "Quote-CPU", 50, null, 1);
        assertNull(itemOf(hardwareQueryService.list("CPU", null, null, null, null, null, 1, 50), id).price());

        record(id, "JD", "800.00");

        HardwareListItem item = itemOf(hardwareQueryService.list("CPU", null, null, null, null, null, 1, 50), id);
        assertEquals(0, new BigDecimal("800.00").compareTo(item.price()), "追加报价后价格立即变化");
        assertEquals("JD", item.platform());
        assertEquals(PriceStatus.FRESH, item.priceStatus());
    }

    @Test
    void brandOptionsShouldIgnoreCurrentBrandFilter() {
        HardwarePageResult result = hardwareQueryService.list("CPU", List.of("AMD"), null, null, null, null, 1, 50);

        assertEquals(List.of("AMD", "Intel"), result.brandOptions(), "品牌选项不受已选品牌影响");
    }

    @Test
    void shouldRejectInvalidQuery() {
        assertBadRequest(() -> hardwareQueryService.list("FOO", null, null, null, null, null, 1, 12));
        assertBadRequest(() -> hardwareQueryService.list(null, null, new BigDecimal("-1"), null, null, null, 1, 12));
        assertBadRequest(() -> hardwareQueryService.list(null, null,
                new BigDecimal("100"), new BigDecimal("50"), null, null, 1, 12));
        assertBadRequest(() -> hardwareQueryService.list(null, null, null, null, null, "foo", 1, 12));
    }

    private int countOf(String category) {
        return hardwareQueryService.categorySummaries().stream()
                .filter(summary -> category.equals(summary.category()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少类目：" + category))
                .onSaleCount();
    }

    private HardwareListItem itemOf(HardwarePageResult result, Long hardwareId) {
        return result.items().stream()
                .filter(item -> hardwareId.equals(item.id()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("列表缺少型号：" + hardwareId));
    }

    private void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        BusinessException ex = assertThrows(BusinessException.class, executable);
        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
    }

    private Long newHardware(String category, String brand, String model,
                             Integer perfScore, BigDecimal refPrice, int status) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand(brand);
        hardware.setModel(model);
        hardware.setParams("{}");
        hardware.setCompatTags("{}");
        hardware.setPerfScore(perfScore);
        hardware.setRefPrice(refPrice);
        hardware.setStatus(status);
        hardwareMapper.insert(hardware);
        return hardware.getId();
    }

    private void record(Long hardwareId, String platform, String amount) {
        priceService.recordSnapshot(hardwareId, platform, new BigDecimal(amount), "测试店铺", null,
                LocalDateTime.now());
    }
}
