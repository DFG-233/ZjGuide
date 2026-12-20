package com.zjguide.data;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.BuildCheckService;
import com.zjguide.service.PresetCompatSelfCheckService;
import com.zjguide.service.dto.BuildCheckResult;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.PresetSelfCheckResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B05 预置方案数据校验：20 套 PRESET、每套九槽位、0 阻断、0 提醒。
 */
@SpringBootTest
@Transactional
class PresetBuildSeedTest {

    private static final Set<String> SLOTS = Set.of(
            "CPU", "MOTHERBOARD", "RAM", "GPU", "SSD", "PSU", "CASE", "COOLER", "MONITOR");

    @Autowired
    private BuildMapper buildMapper;

    @Autowired
    private BuildItemMapper buildItemMapper;

    @Autowired
    private HardwareMapper hardwareMapper;

    @Autowired
    private PresetCompatSelfCheckService presetCompatSelfCheckService;

    @Autowired
    private BuildCheckService buildCheckService;

    @Test
    void shouldSeedExactlyTwentyPresetBuilds() {
        List<Build> presets = presets();
        assertEquals(20, presets.size());
        assertEquals(101L, presets.get(0).getId());
        assertEquals(120L, presets.get(19).getId());

        Set<String> shareCodes = presets.stream().map(Build::getShareCode).collect(Collectors.toSet());
        assertEquals(20, shareCodes.size());
        for (Build preset : presets) {
            assertNull(preset.getUserId());
            assertEquals("PRESET", preset.getSource());
            assertEquals(1, preset.getStatus());
            assertTrue(preset.getTotalPrice().compareTo(BigDecimal.ZERO) > 0);
        }
    }

    @Test
    void eachPresetShouldHaveNineSlotsAndSummedTotal() {
        for (Build preset : presets()) {
            List<BuildItem> items = itemsOf(preset.getId());
            assertEquals(9, items.size(), preset.getTitle());
            assertEquals(SLOTS, items.stream().map(BuildItem::getCategory).collect(Collectors.toSet()));

            Set<Long> hardwareIds = items.stream().map(BuildItem::getHardwareId).collect(Collectors.toSet());
            assertEquals(9, hardwareIds.size(), "同一硬件不应重复出现在一套方案中");

            BigDecimal expected = BigDecimal.ZERO;
            for (BuildItem item : items) {
                assertNull(item.getPlatform(), "本轮不使用平台报价");
                assertTrue(item.getQty() > 0);
                assertTrue(item.getUnitPrice().compareTo(BigDecimal.ZERO) > 0);
                Hardware hardware = hardwareMapper.selectById(item.getHardwareId());
                assertNotNull(hardware);
                assertEquals(0, hardware.getRefPrice().compareTo(item.getUnitPrice()),
                        "单价快照应等于硬件参考价：" + hardware.getModel());
                expected = expected.add(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQty())));
            }
            assertEquals(0, expected.compareTo(preset.getTotalPrice()),
                    "总价应等于明细合计：" + preset.getTitle());
        }
    }

    @Test
    void allPresetsShouldPassCompatSelfCheck() {
        PresetSelfCheckResult result = presetCompatSelfCheckService.checkAllPresetBuilds();
        assertEquals(20, result.presetCount());
        assertEquals(0, result.blockedCount());
        assertTrue(result.blocked().isEmpty());
    }

    @Test
    void allPresetsShouldHaveNoBlockAndNoWarn() {
        for (Build preset : presets()) {
            List<BuildItemInput> inputs = itemsOf(preset.getId()).stream()
                    .map(item -> new BuildItemInput(item.getHardwareId(), item.getCategory(), item.getQty()))
                    .toList();
            BuildCheckResult checked = buildCheckService.check(inputs);
            assertFalse(checked.hasBlock(), preset.getTitle() + " 存在阻断项");
            assertEquals(0, checked.warnCount(), preset.getTitle() + " 存在提醒项");
        }
    }

    private List<Build> presets() {
        return buildMapper.selectList(new LambdaQueryWrapper<Build>()
                .eq(Build::getSource, "PRESET")
                .isNull(Build::getUserId)
                .orderByAsc(Build::getId));
    }

    private List<BuildItem> itemsOf(Long buildId) {
        return buildItemMapper.selectList(new LambdaQueryWrapper<BuildItem>()
                .eq(BuildItem::getBuildId, buildId)
                .orderByAsc(BuildItem::getCategory));
    }
}
