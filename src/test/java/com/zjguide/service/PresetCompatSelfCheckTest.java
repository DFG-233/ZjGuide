package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.config.DataSeedCheckRunner;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.PresetSelfCheckResult;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B05 丙侧自检测试：复用 B02 试算口径校验 PRESET 方案 0 阻断，并验证启动拦截。
 */
@SpringBootTest
@Transactional
class PresetCompatSelfCheckTest {

    @Autowired
    private PresetCompatSelfCheckService presetCompatSelfCheckService;
    @Autowired
    private DataSeedCheckRunner dataSeedCheckRunner;
    @Autowired
    private BuildMapper buildMapper;
    @Autowired
    private BuildItemMapper buildItemMapper;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceService priceService;

    @Test
    void seededPresetsShouldPassSelfCheck() {
        PresetSelfCheckResult result = presetCompatSelfCheckService.checkAllPresetBuilds();

        assertEquals(20, result.presetCount());
        assertEquals(0, result.blockedCount());
        assertTrue(result.blocked().isEmpty());
    }

    @Test
    void compatiblePresetShouldPassSelfCheck() {
        int baseline = presetCompatSelfCheckService.checkAllPresetBuilds().presetCount();
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "1000.00");
        Long board = newHardware("MOTHERBOARD",
                "{\"socket\":\"AM5\",\"memoryType\":\"DDR5\",\"formFactor\":\"ATX\",\"m2Slots\":2}",
                "900.00");
        Long ram = newHardware("RAM", "{\"memoryType\":\"DDR5\"}", "300.00");
        newPreset("兼容预置方案", List.of(
                item(cpu, "CPU", 1),
                item(board, "MOTHERBOARD", 1),
                item(ram, "RAM", 2)));

        PresetSelfCheckResult result = presetCompatSelfCheckService.checkAllPresetBuilds();

        assertEquals(baseline + 1, result.presetCount());
        assertEquals(0, result.blockedCount());
        assertTrue(result.blocked().isEmpty());
    }

    @Test
    void blockedPresetShouldBeReported() {
        int baseline = presetCompatSelfCheckService.checkAllPresetBuilds().presetCount();
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "1000.00");
        Long board = newHardware("MOTHERBOARD",
                "{\"socket\":\"LGA1700\",\"memoryType\":\"DDR4\",\"formFactor\":\"ATX\",\"m2Slots\":2}",
                "800.00");
        Long ram = newHardware("RAM", "{\"memoryType\":\"DDR4\"}", "250.00");
        newPreset("阻断预置方案", List.of(
                item(cpu, "CPU", 1),
                item(board, "MOTHERBOARD", 1),
                item(ram, "RAM", 2)));

        PresetSelfCheckResult result = presetCompatSelfCheckService.checkAllPresetBuilds();

        assertEquals(baseline + 1, result.presetCount());
        assertEquals(1, result.blockedCount());
        assertEquals(1, result.blocked().size());
        assertTrue(result.blocked().get(0).blockMessages().stream()
                .anyMatch(message -> message.contains("FR-CP-01") && message.contains("插槽")));
    }

    @Test
    void offlineHardwarePresetShouldBeReportedWithoutThrowing() {
        int baseline = presetCompatSelfCheckService.checkAllPresetBuilds().presetCount();
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\"}", "1000.00");
        Hardware hardware = hardwareMapper.selectById(cpu);
        hardware.setStatus(0);
        hardwareMapper.updateById(hardware);
        newPreset("硬件下架预置方案", List.of(item(cpu, "CPU", 1)));

        PresetSelfCheckResult result = presetCompatSelfCheckService.checkAllPresetBuilds();

        assertEquals(baseline + 1, result.presetCount());
        assertEquals(1, result.blockedCount());
        assertTrue(result.blocked().get(0).blockMessages().stream()
                .anyMatch(message -> message.contains("硬件已下架")));
    }

    @Test
    void runnerShouldRejectStartupWhenPresetHasBlock() {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "1000.00");
        Long board = newHardware("MOTHERBOARD",
                "{\"socket\":\"LGA1700\",\"memoryType\":\"DDR4\",\"formFactor\":\"ATX\",\"m2Slots\":2}",
                "800.00");
        newPreset("启动阻断预置方案", List.of(
                item(cpu, "CPU", 1),
                item(board, "MOTHERBOARD", 1)));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> dataSeedCheckRunner.run(null));

        assertTrue(ex.getMessage().contains("平台预置方案自检失败"));
        assertTrue(ex.getMessage().contains("启动阻断预置方案"));
    }

    @Test
    void runnerShouldAcceptStartupWhenExactlyTwentyPresets() {
        // 种子数据恰好 20 套且 0 阻断，启动自检应通过
        dataSeedCheckRunner.run(null);
    }

    @Test
    void runnerShouldRejectStartupWhenPresetCountIsNotTwenty() {
        // 删除一套种子，数量变为 19 套、仍 0 阻断，应被严格数量断言拦截
        List<Build> presets = buildMapper.selectList(new LambdaQueryWrapper<Build>()
                .eq(Build::getSource, "PRESET")
                .isNull(Build::getUserId));
        assertEquals(20, presets.size());
        Long victim = presets.get(0).getId();
        buildItemMapper.delete(new LambdaQueryWrapper<BuildItem>()
                .eq(BuildItem::getBuildId, victim));
        buildMapper.deleteById(victim);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> dataSeedCheckRunner.run(null));

        assertTrue(ex.getMessage().contains("平台预置方案数量自检失败"));
        assertTrue(ex.getMessage().contains("期望 20 套"));
        assertTrue(ex.getMessage().contains("实际 19 套"));
    }

    private Long newHardware(String category, String compatTags, String price) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("PresetBrand");
        hardware.setModel(category + "-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(60);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        priceService.recordSnapshot(hardware.getId(), "JD", new BigDecimal(price),
                "测试店铺", null, LocalDateTime.now());
        return hardware.getId();
    }

    private Long newPreset(String title, List<BuildItemInput> inputs) {
        Build preset = new Build();
        preset.setUserId(null);
        preset.setTitle(title);
        preset.setSource("PRESET");
        preset.setTotalPrice(BigDecimal.ZERO);
        preset.setStatus(1);
        preset.setShareCode(Build.newShareCode());
        preset.setCreatedAt(LocalDateTime.now());
        preset.setUpdatedAt(LocalDateTime.now());
        buildMapper.insert(preset);

        for (BuildItemInput input : inputs) {
            BuildItem row = new BuildItem();
            row.setBuildId(preset.getId());
            row.setHardwareId(input.hardwareId());
            row.setCategory(input.category());
            row.setQty(input.qty());
            row.setUnitPrice(BigDecimal.ZERO);
            row.setPlatform("JD");
            buildItemMapper.insert(row);
        }
        return preset.getId();
    }

    private BuildItemInput item(Long hardwareId, String category, Integer qty) {
        return new BuildItemInput(hardwareId, category, qty);
    }
}
