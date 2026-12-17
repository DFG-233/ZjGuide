package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.engine.CompatLevel;
import com.zjguide.service.dto.BuildCheckResult;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.price.PriceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B02 实时试算服务测试：计价、来源、缺价容错、block/warn 返回与入参校验。
 */
@SpringBootTest
@Transactional
class BuildCheckServiceTest {

    @Autowired
    private BuildCheckService buildCheckService;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceService priceService;

    @Test
    void emptyItemsShouldReturnZeroWithoutError() {
        BuildCheckResult result = buildCheckService.check(List.of());

        assertEquals(0, new BigDecimal("0.00").compareTo(result.totalPrice()));
        assertTrue(result.complete());
        assertFalse(result.hasBlock());
        assertTrue(result.items().isEmpty());
        assertTrue(result.compatResults().isEmpty());
    }

    @Test
    void checkShouldPriceItemsWithPlatformAndQuantity() {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\"}", "1000.00");
        Long ram = newHardware("RAM", "{\"memoryType\":\"DDR5\"}", "300.00");

        BuildCheckResult result = buildCheckService.check(List.of(
                item(cpu, "CPU", 1),
                item(ram, "RAM", 2)));

        assertEquals(0, new BigDecimal("1600.00").compareTo(result.totalPrice()));
        assertTrue(result.complete());
        assertEquals(2, result.items().size());
        assertEquals("JD", result.items().get(0).platform());
        assertFalse(result.hasBlock());
    }

    @Test
    void missingPriceShouldBeToleratedAndMarkedIncomplete() {
        Long cpu = newHardware("CPU", "{}", null);
        Long gpu = newHardware("GPU", "{}", "2500.00");

        BuildCheckResult result = buildCheckService.check(List.of(
                item(cpu, "CPU", 1),
                item(gpu, "GPU", 1)));

        assertFalse(result.complete());
        assertEquals(1, result.unavailableCount());
        assertEquals(0, new BigDecimal("2500.00").compareTo(result.totalPrice()));
    }

    @Test
    void blockedCompatibilityShouldBeReturnedNotThrown() {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "1000.00");
        Long board = newHardware("MOTHERBOARD",
                "{\"socket\":\"LGA1700\",\"memoryType\":\"DDR4\",\"formFactor\":\"MATX\",\"m2Slots\":2}",
                "800.00");

        BuildCheckResult result = buildCheckService.check(List.of(
                item(cpu, "CPU", 1),
                item(board, "MOTHERBOARD", 1)));

        assertTrue(result.hasBlock());
        assertTrue(result.blockCount() >= 1);
        assertTrue(result.compatResults().stream()
                .anyMatch(r -> r.level() == CompatLevel.BLOCK
                        && r.message().contains("插槽")));
    }

    @Test
    void incompleteBuildShouldReturnWarnNotFakePass() {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\"}", "1000.00");

        BuildCheckResult result = buildCheckService.check(List.of(item(cpu, "CPU", 1)));

        assertTrue(result.warnCount() >= 1);
        assertTrue(result.compatResults().stream()
                .anyMatch(r -> r.level() == CompatLevel.WARN
                        && r.message().contains("缺少 CPU 或主板")));
    }

    @Test
    void duplicateSlotShouldReturnBadRequest() {
        Long cpu = newHardware("CPU", "{}", "1000.00");

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildCheckService.check(List.of(
                        item(cpu, "CPU", 1), item(cpu, "GPU", 1)))).getCode());
    }

    @Test
    void invalidSlotOrQuantityShouldReturnBadRequest() {
        Long cpu = newHardware("CPU", "{}", "1000.00");

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildCheckService.check(List.of(item(cpu, "INVALID", 1)))).getCode());
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildCheckService.check(List.of(item(cpu, "CPU", 0)))).getCode());
    }

    @Test
    void categoryMismatchShouldReturnBadRequest() {
        Long cpu = newHardware("CPU", "{}", "1000.00");

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildCheckService.check(List.of(item(cpu, "GPU", 1)))).getCode());
    }

    private Long newHardware(String category, String compatTags, String price) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("CheckBrand");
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
}
