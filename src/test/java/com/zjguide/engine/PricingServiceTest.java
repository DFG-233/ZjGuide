package com.zjguide.engine;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.price.PriceService;
import com.zjguide.service.price.PriceStatus;
import com.zjguide.service.price.dto.QuoteItem;
import com.zjguide.service.price.dto.QuoteLine;
import com.zjguide.service.price.dto.QuoteResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P02 统一计价。真实连库（H2 + Flyway），事务回滚，不污染 V3 样本。
 */
@SpringBootTest
@Transactional
class PricingServiceTest {

    @Autowired
    private PricingService pricingService;

    @Autowired
    private PriceService priceService;

    @Autowired
    private HardwareMapper hardwareMapper;

    @Test
    void priceOfShouldUseLowestPriceOfHardware() {
        Long cpu = newHardware("CPU", "P-PRICE-OF", null);
        record(cpu, "JD", "1200.00");
        record(cpu, "PDD", "1100.00");

        PricingService.PricedItem item = pricingService.priceOf(cpu);

        assertEquals(0, new BigDecimal("1100.00").compareTo(item.unitPrice()));
        assertEquals("PDD", item.platform());
        assertEquals(PriceStatus.FRESH, item.status());
    }

    @Test
    void priceOfShouldBeUnavailableWithoutQuote() {
        Long gpu = newHardware("GPU", "P-PRICE-NONE", null);

        PricingService.PricedItem item = pricingService.priceOf(gpu);

        assertNull(item.unitPrice(), "无报价时单价为 null，不是 0");
        assertEquals(PriceStatus.UNAVAILABLE, item.status());
    }

    @Test
    void shouldSumByLowestPriceTimesQty() {
        Long cpu = newHardware("CPU", "P-CPU", null);
        Long ram = newHardware("RAM", "P-RAM", null);
        record(cpu, "JD", "1200.00");
        record(cpu, "TAOBAO", "1150.00");
        record(ram, "JD", "400.00");

        QuoteResult result = pricingService.quote(List.of(
                new QuoteLine(cpu, 1),
                new QuoteLine(ram, 2)));

        assertEquals(2, result.items().size());
        assertEquals(0, new BigDecimal("1150.00").compareTo(itemOf(result, cpu).unitPrice()), "每件取最低价");
        assertEquals("TAOBAO", itemOf(result, cpu).platform());
        assertEquals(0, new BigDecimal("800.00").compareTo(itemOf(result, ram).subtotal()), "小计要乘数量");
        assertEquals(0, new BigDecimal("1950.00").compareTo(result.totalPrice()));
        assertTrue(result.complete());
        assertEquals(0, result.unavailableCount());
        assertEquals(0, result.referencePriceCount());
    }

    @Test
    void nullQtyShouldDefaultToOne() {
        Long gpu = newHardware("GPU", "P-GPU-DEFAULT", null);
        record(gpu, "JD", "2999.00");

        QuoteResult result = pricingService.quote(List.of(new QuoteLine(gpu, null)));

        assertEquals(1, itemOf(result, gpu).qty());
        assertEquals(0, new BigDecimal("2999.00").compareTo(result.totalPrice()));
    }

    @Test
    void unavailableItemShouldNotBeCountedAsZero() {
        Long cpu = newHardware("CPU", "P-MISSING", null);
        Long gpu = newHardware("GPU", "P-OK", null);
        record(cpu, "JD", "1200.00");

        QuoteResult result = pricingService.quote(List.of(
                new QuoteLine(cpu, 1),
                new QuoteLine(gpu, 1)));

        QuoteItem missing = itemOf(result, gpu);
        assertEquals(PriceStatus.UNAVAILABLE, missing.status());
        assertNull(missing.unitPrice(), "缺价件单价为 null，不是 0");
        assertNull(missing.subtotal());
        assertEquals(1, result.unavailableCount());
        assertFalse(result.complete(), "有缺价件时方案不完整");
        assertEquals(0, new BigDecimal("1200.00").compareTo(result.totalPrice()), "缺价件不能按 0 元计入总价");
    }

    @Test
    void allUnavailableShouldYieldZeroTotalAndIncomplete() {
        Long cpu = newHardware("CPU", "P-ALL-MISSING-1", null);
        Long gpu = newHardware("GPU", "P-ALL-MISSING-2", null);

        QuoteResult result = pricingService.quote(List.of(
                new QuoteLine(cpu, 1),
                new QuoteLine(gpu, 1)));

        assertEquals(0, BigDecimal.ZERO.compareTo(result.totalPrice()));
        assertEquals(2, result.unavailableCount());
        assertFalse(result.complete());
    }

    @Test
    void referencePriceShouldBeCountedAndMarked() {
        Long gpu = newHardware("GPU", "P-REF", new BigDecimal("800.00"));
        priceService.recordSnapshot(gpu, "JD", new BigDecimal("900.00"), "测试店铺", null,
                LocalDateTime.now().minusHours(20));

        QuoteResult result = pricingService.quote(List.of(new QuoteLine(gpu, 1)));

        QuoteItem item = itemOf(result, gpu);
        assertEquals(PriceStatus.REFERENCE_PRICE, item.status());
        assertEquals(0, new BigDecimal("800.00").compareTo(item.unitPrice()), "过期降级用参考价");
        assertEquals("参考价，价格可能已变动", item.note());
        assertEquals(1, result.referencePriceCount());
        assertTrue(result.complete(), "参考价仍算有价，方案完整");
        assertEquals(0, new BigDecimal("800.00").compareTo(result.totalPrice()));
    }

    @Test
    void duplicateHardwareShouldMergeQty() {
        Long fan = newHardware("COOLER", "P-DUP", null);
        record(fan, "JD", "100.00");

        QuoteResult result = pricingService.quote(List.of(
                new QuoteLine(fan, 1),
                new QuoteLine(fan, 2)));

        assertEquals(1, result.items().size(), "同一硬件合并为一行");
        assertEquals(3, itemOf(result, fan).qty());
        assertEquals(0, new BigDecimal("300.00").compareTo(result.totalPrice()));
    }

    @Test
    void invalidInputShouldBeRejected() {
        Long cpu = newHardware("CPU", "P-INVALID", null);

        BusinessException empty = assertThrows(BusinessException.class, () -> pricingService.quote(List.of()));
        assertEquals(ErrorCode.BAD_REQUEST, empty.getCode());

        BusinessException zeroQty = assertThrows(BusinessException.class,
                () -> pricingService.quote(List.of(new QuoteLine(cpu, 0))));
        assertEquals(ErrorCode.BAD_REQUEST, zeroQty.getCode());

        BusinessException noId = assertThrows(BusinessException.class,
                () -> pricingService.quote(List.of(new QuoteLine(null, 1))));
        assertEquals(ErrorCode.BAD_REQUEST, noId.getCode());
    }

    @Test
    void unknownHardwareShouldThrowNotFound() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> pricingService.quote(List.of(new QuoteLine(999_999L, 1))));
        assertEquals(ErrorCode.NOT_FOUND, ex.getCode());
    }

    @Test
    void batchViewShouldSkipUnknownIds() {
        Long cpu = newHardware("CPU", "P-BATCH", null);
        record(cpu, "JD", "500.00");

        var views = priceService.viewPricesBatch(List.of(cpu, 999_999L));

        assertEquals(1, views.size(), "批量查询跳过不存在的 ID");
        assertEquals(cpu, views.get(0).hardwareId());
        assertNotNull(views.get(0).category());
        assertEquals(3, views.get(0).platforms().size());

        assertEquals(1, pricingService.priceOfBatch(List.of(cpu, 999_999L)).size());
    }

    private Long newHardware(String category, String model, BigDecimal refPrice) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("TestBrand");
        hardware.setModel(model);
        hardware.setParams("{}");
        hardware.setCompatTags("{}");
        hardware.setPerfScore(50);
        hardware.setRefPrice(refPrice);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        return hardware.getId();
    }

    private void record(Long hardwareId, String platform, String amount) {
        priceService.recordSnapshot(hardwareId, platform, new BigDecimal(amount), "测试店铺", null,
                LocalDateTime.now());
    }

    private QuoteItem itemOf(QuoteResult result, Long hardwareId) {
        return result.items().stream()
                .filter(item -> hardwareId.equals(item.hardwareId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少明细：" + hardwareId));
    }
}
