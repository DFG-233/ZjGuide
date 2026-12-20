package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildSwapRequest;
import com.zjguide.service.dto.BuildSwapResult;
import com.zjguide.service.price.PriceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B06 一键改配服务测试：同档位筛选、价差/性能差、替换后试算与入参校验。
 */
@SpringBootTest
@Transactional
class BuildSwapServiceTest {

    @Autowired
    private BuildSwapService buildSwapService;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceService priceService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void isolateCatalog() {
        jdbcTemplate.update("update hardware set status = 0");
    }

    @Test
    void shouldReturnSameTierOptionsWithPriceAndPerfDiff() {
        Long base = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "1000.00", 70);
        Long board = newHardware("MOTHERBOARD",
                "{\"socket\":\"AM5\",\"memoryType\":\"DDR5\",\"formFactor\":\"ATX\",\"m2Slots\":2}",
                "800.00", 60);
        Long compatible = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "900.00", 72);
        Long incompatible = newHardware("CPU", "{\"socket\":\"LGA1700\",\"tdp\":120}", "950.00", 68);
        Long noPrice = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", null, 70);
        newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "500.00", 95);

        BuildSwapResult result = buildSwapService.options(new BuildSwapRequest(
                List.of(item(base, "CPU", 1), item(board, "MOTHERBOARD", 1)), "CPU"));

        assertEquals(base, result.base().hardwareId());
        assertEquals(3, result.options().size());
        assertTrue(result.options().stream().allMatch(o -> Math.abs(o.perfDelta()) <= 10));

        BuildSwapResult.SwapOption ok = find(result, compatible);
        assertEquals(2, ok.perfDelta());
        assertEquals(0, new BigDecimal("-100.00").compareTo(ok.priceDelta()));
        assertEquals("+2", ok.perfDeltaText());
        assertEquals("-¥100.00", ok.priceDeltaText());
        assertFalse(ok.hasBlock());
        assertEquals(0, new BigDecimal("1700.00").compareTo(ok.totalPrice()));
        assertTrue(ok.complete());

        assertTrue(find(result, incompatible).hasBlock());
        BuildSwapResult.SwapOption unavailable = find(result, noPrice);
        assertNull(unavailable.priceDelta());
        assertEquals("暂无报价", unavailable.priceDeltaText());
        assertFalse(unavailable.complete());
    }

    @Test
    void unknownTargetSlotShouldReturnBadRequest() {
        Long cpu = newHardware("CPU", "{}", "1000.00", 70);

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildSwapService.options(new BuildSwapRequest(
                        List.of(item(cpu, "CPU", 1)), "INVALID"))).getCode());
    }

    @Test
    void targetSlotWithoutSelectionShouldReturnBadRequest() {
        Long cpu = newHardware("CPU", "{}", "1000.00", 70);

        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildSwapService.options(new BuildSwapRequest(
                        List.of(item(cpu, "CPU", 1)), "GPU"))).getCode());
    }

    private BuildSwapResult.SwapOption find(BuildSwapResult result, Long hardwareId) {
        return result.options().stream()
                .filter(option -> hardwareId.equals(option.hardwareId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("候选缺失：" + hardwareId));
    }

    private Long newHardware(String category, String compatTags, String price, int perfScore) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("SwapBrand");
        hardware.setModel(category + "-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(perfScore);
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
