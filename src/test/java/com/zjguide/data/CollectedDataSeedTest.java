package com.zjguide.data;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.HardwareAlias;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.HardwareAliasMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.domain.mapper.PriceMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * V6 采集数据入库校验：真实连库，验证 74 条新硬件、222 条别名与 8 条报价快照。
 */
@SpringBootTest
@Transactional
class CollectedDataSeedTest {

    private static final long FIRST_NEW_ID = 29L;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private HardwareMapper hardwareMapper;

    @Autowired
    private HardwareAliasMapper aliasMapper;

    @Autowired
    private PriceMapper priceMapper;

    @Test
    void hardwareTotalShouldBeOneHundredAndTwo() {
        assertEquals(102L, hardwareMapper.selectCount(null));
    }

    @Test
    void newHardwareCountsByCategoryShouldMatchCollection() {
        List<Hardware> fresh = newHardware();
        assertEquals(74, fresh.size());
        Map<String, Long> counts = fresh.stream()
                .collect(Collectors.groupingBy(Hardware::getCategory, Collectors.counting()));
        assertEquals(10L, counts.get("CPU"));
        assertEquals(10L, counts.get("MOTHERBOARD"));
        assertEquals(9L, counts.get("RAM"));
        assertEquals(13L, counts.get("GPU"));
        assertEquals(10L, counts.get("SSD"));
        assertEquals(5L, counts.get("MONITOR"));
        assertEquals(7L, counts.get("PSU"));
        assertEquals(5L, counts.get("CASE"));
        assertEquals(5L, counts.get("COOLER"));
    }

    @Test
    void newHardwareShouldBeOnSaleWithValidJsonAndPrice() throws Exception {
        for (Hardware hardware : newHardware()) {
            assertEquals(1, hardware.getStatus(), hardware.getBrand() + " " + hardware.getModel());
            assertNotNull(hardware.getPerfScore());
            assertTrue(hardware.getPerfScore() >= 0 && hardware.getPerfScore() <= 100);
            assertNotNull(hardware.getRefPrice());
            assertTrue(hardware.getRefPrice().compareTo(BigDecimal.ZERO) > 0);
            JsonNode params = MAPPER.readTree(hardware.getParams());
            JsonNode compat = MAPPER.readTree(hardware.getCompatTags());
            assertTrue(params.isObject());
            assertTrue(compat.isObject());
        }
    }

    @Test
    void newAliasesShouldBeThreePerHardwareAndGloballyUnique() {
        List<HardwareAlias> fresh = aliasMapper.selectList(new LambdaQueryWrapper<HardwareAlias>()
                .ge(HardwareAlias::getHardwareId, FIRST_NEW_ID));
        assertEquals(222, fresh.size());

        Map<Long, Long> perHardware = fresh.stream()
                .collect(Collectors.groupingBy(HardwareAlias::getHardwareId, Collectors.counting()));
        assertEquals(74, perHardware.size());
        perHardware.forEach((id, count) -> assertEquals(3L, count, "hardware " + id));

        Set<String> norms = fresh.stream()
                .map(HardwareAlias::getAliasNorm)
                .collect(Collectors.toSet());
        assertEquals(222, norms.size());
        assertEquals(306L, aliasMapper.selectCount(null));
    }

    @Test
    void newPricesShouldBeEightJdSnapshotsWithSixHourValidity() {
        List<Price> fresh = priceMapper.selectList(new LambdaQueryWrapper<Price>()
                .ge(Price::getHardwareId, FIRST_NEW_ID));
        assertEquals(8, fresh.size());
        for (Price price : fresh) {
            assertEquals("JD", price.getPlatform());
            assertTrue(price.getPrice().compareTo(BigDecimal.ZERO) > 0);
            assertNotNull(price.getUrl());
            assertEquals(price.getFetchedAt().plusHours(6), price.getExpiresAt());
        }
    }

    @Test
    void lga1851BoardAndEightHundredFiftyWattPsuShouldExist() throws Exception {
        Hardware board = hardwareMapper.selectOne(new LambdaQueryWrapper<Hardware>()
                .eq(Hardware::getBrand, "MSI")
                .eq(Hardware::getModel, "MAG B860M MORTAR WIFI DDR5"));
        assertNotNull(board);
        JsonNode boardCompat = MAPPER.readTree(board.getCompatTags());
        assertEquals("LGA1851", boardCompat.get("socket").asText());
        assertEquals("DDR5", boardCompat.get("memoryType").asText());

        Hardware psu = hardwareMapper.selectOne(new LambdaQueryWrapper<Hardware>()
                .eq(Hardware::getBrand, "Seasonic")
                .eq(Hardware::getModel, "FOCUS GX-850 850W"));
        assertNotNull(psu);
        JsonNode psuCompat = MAPPER.readTree(psu.getCompatTags());
        assertEquals(850, psuCompat.get("wattage").asInt());
        assertEquals(2, psuCompat.get("pcie8pinCount").asInt());
    }

    @Test
    void newHardwareShouldNotDuplicateExistingModels() {
        List<Hardware> all = hardwareMapper.selectList(null);
        Set<String> keys = all.stream()
                .map(h -> h.getBrand() + "|" + h.getModel())
                .collect(Collectors.toSet());
        assertEquals(all.size(), keys.size());
        assertFalse(keys.contains("MSI|PRO B650M-A WIFI"), "被替换的型号不应再入库");
    }

    private List<Hardware> newHardware() {
        return hardwareMapper.selectList(new LambdaQueryWrapper<Hardware>()
                .ge(Hardware::getId, FIRST_NEW_ID)
                .orderByAsc(Hardware::getId));
    }
}
