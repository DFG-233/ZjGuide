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
 * H02 列表筛选分页。真实连库（H2 + Flyway），事务回滚，不污染种子数据。
 *
 * <p>种子口径（V3 的 28 条 + V6 采集的 74 条）：102 条全部在售；
 * 报价已过期或缺失的型号按 ref_price 降级，没有参考价的为无价件。</p>
 */
@SpringBootTest
@Transactional
class HardwareQueryServiceTest {

    private static final int ON_SALE_TOTAL = 102;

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
        assertEquals(14, summaries.get(0).onSaleCount());
        assertEquals("MONITOR", summaries.get(8).category());
        assertEquals(ON_SALE_TOTAL,
                summaries.stream().mapToInt(CategorySummary::onSaleCount).sum());
    }

    @Test
    void defaultPagingShouldBeTwelvePerPage() {
        HardwarePageResult result = hardwareQueryService.list(null, null, null, null, null, null, null, null);

        assertEquals(1, result.page());
        assertEquals(HardwareQueryService.DEFAULT_PAGE_SIZE, result.size());
        assertEquals(12, result.items().size());
        assertEquals(ON_SALE_TOTAL, result.total());
        assertEquals(9, result.totalPages());
    }

    @Test
    void pageSizeShouldBeCappedAtFiftyAndFallBackToTwelve() {
        HardwarePageResult capped = hardwareQueryService.list(null, null, null, null, null, null, 1, 99);
        assertEquals(HardwareQueryService.MAX_PAGE_SIZE, capped.size());
        assertEquals(50, capped.items().size());

        HardwarePageResult fallback = hardwareQueryService.list(null, null, null, null, null, null, 1, 0);
        assertEquals(HardwareQueryService.DEFAULT_PAGE_SIZE, fallback.size());
        assertEquals(12, fallback.items().size());
    }

    @Test
    void pageBeyondLastShouldReturnEmptyItemsButKeepTotal() {
        HardwarePageResult result = hardwareQueryService.list(null, null, null, null, null, null, 100, 12);

        assertTrue(result.items().isEmpty());
        assertEquals(ON_SALE_TOTAL, result.total());
        assertEquals(9, result.totalPages());
    }

    @Test
    void lastPageShouldReturnRemainingItems() {
        HardwarePageResult result = hardwareQueryService.list(null, null, null, null, null, null, 9, 12);

        assertEquals(6, result.items().size());
        assertEquals(9, result.page());
    }

    @Test
    void shouldFilterByCategoryIgnoringCase() {
        HardwarePageResult result = hardwareQueryService.list("cpu", null, null, null, null, null, 1, 50);

        assertEquals(14, result.total());
        assertTrue(result.items().stream().allMatch(item -> "CPU".equals(item.category())));
        HardwareListItem noPrice = itemOf(result, 1L);
        assertEquals(PriceStatus.UNAVAILABLE, noPrice.priceStatus());
        assertEquals("暂无报价", noPrice.note());
    }

    @Test
    void shouldFilterByBrands() {
        HardwarePageResult amd = hardwareQueryService.list("CPU", List.of("AMD"), null, null, null, null, 1, 50);

        assertEquals(9, amd.total());
        assertTrue(amd.items().stream().allMatch(item -> "AMD".equals(item.brand())));

        HardwarePageResult blank = hardwareQueryService.list("CPU", List.of(" "), null, null, null, null, 1, 50);
        assertEquals(14, blank.total(), "空白品牌视为不限");
    }

    @Test
    void shouldFilterByPriceRangeInclusive() {
        // RAM 仅 V3 样本有报价快照：9=1899、10=999、11=419；新入库型号无快照，价格过滤时不计入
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

        assertEquals(16, result.total());
        assertEquals(0, new BigDecimal("2949.00").compareTo(result.items().get(0).price()));
        assertEquals(12L, result.items().get(0).id());
        assertNull(result.items().get(result.items().size() - 1).price(), "无价件排在最后，不插在中间");
        assertEquals(70L, result.items().get(result.items().size() - 1).id());
    }

    @Test
    void shouldSortByPriceDescendingWithUnavailableLast() {
        HardwarePageResult result = hardwareQueryService.list("GPU", null, null, null, null, "price_desc", 1, 50);

        assertEquals(0, new BigDecimal("4399.00").compareTo(result.items().get(0).price()));
        assertNull(result.items().get(result.items().size() - 1).price(), "价格降序时无价件同样沉底");
        assertEquals(70L, result.items().get(result.items().size() - 1).id());
    }

    @Test
    void shouldBreakPriceTieByPlatformPriority() {
        Long jd = newHardware("GPU", "TieBrand", "Tie-JD", 50, null, 1);
        Long taobao = newHardware("GPU", "TieBrand", "Tie-TAOBAO", 50, null, 1);
        record(jd, "JD", "99999.00");
        record(taobao, "TAOBAO", "99999.00");

        HardwarePageResult result = hardwareQueryService.list("GPU", null, null, null, null, "price_asc", 1, 50);

        List<Long> ids = result.items().stream().map(HardwareListItem::id).toList();
        assertEquals(List.of(12L, 13L, jd, taobao), ids.subList(0, 4),
                "同价按 JD > TAOBAO > PDD，无价件最后");
    }

    @Test
    void shouldSortByPerfScore() {
        HardwarePageResult desc = hardwareQueryService.list("GPU", null, null, null, null, "perf_desc", 1, 50);
        List<Integer> descScores = desc.items().stream().map(HardwareListItem::perfScore).toList();
        for (int i = 1; i < descScores.size(); i++) {
            assertTrue(descScores.get(i - 1) >= descScores.get(i), "性能分应按降序排列");
        }
        assertEquals(63L, desc.items().get(0).id());
        assertEquals(14L, desc.items().get(desc.items().size() - 1).id());

        HardwarePageResult asc = hardwareQueryService.list("GPU", null, null, null, null, "perf_asc", 1, 50);
        List<Integer> ascScores = asc.items().stream().map(HardwareListItem::perfScore).toList();
        for (int i = 1; i < ascScores.size(); i++) {
            assertTrue(ascScores.get(i - 1) <= ascScores.get(i), "性能分应按升序排列");
        }
        assertEquals(14L, asc.items().get(0).id());
        assertEquals(63L, asc.items().get(asc.items().size() - 1).id());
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
