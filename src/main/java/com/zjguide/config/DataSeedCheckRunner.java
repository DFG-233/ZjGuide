package com.zjguide.config;

import com.zjguide.service.PresetCompatSelfCheckService;
import com.zjguide.service.dto.PresetSelfCheckResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * 启动数据自检。
 *
 * <p>按需求 NFR-04：平台预置方案必须 0 阻断，不通过则应拒绝启动。
 * 乙线 B05 已导入 20 套 PRESET 数据（V7 迁移），故启用严格模式：数量必须恰好
 * {@value #EXPECTED_PRESET_COUNT} 套且逐套 0 阻断，否则抛异常拒绝启动。</p>
 */
@Component
public class DataSeedCheckRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeedCheckRunner.class);

    /** B05 平台预置方案应有数量；V7 迁移已导入 20 套。 */
    private static final int EXPECTED_PRESET_COUNT = 20;

    private final JdbcTemplate jdbcTemplate;
    private final PresetCompatSelfCheckService presetCompatSelfCheckService;

    public DataSeedCheckRunner(JdbcTemplate jdbcTemplate,
                               PresetCompatSelfCheckService presetCompatSelfCheckService) {
        this.jdbcTemplate = jdbcTemplate;
        this.presetCompatSelfCheckService = presetCompatSelfCheckService;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer hardwareCount = jdbcTemplate.queryForObject(
                "select count(*) from hardware where status = 1", Integer.class);
        log.info("启动自检：在售硬件 {} 个", hardwareCount);

        PresetSelfCheckResult result = presetCompatSelfCheckService.checkAllPresetBuilds();
        if (result.blockedCount() > 0) {
            String details = result.blocked().stream()
                    .limit(5)
                    .map(b -> b.buildId() + " " + b.title() + "：" + String.join("；", b.blockMessages()))
                    .collect(Collectors.joining(" | "));
            throw new IllegalStateException(
                    "平台预置方案自检失败：" + result.blockedCount() + " 套存在阻断项；" + details);
        }
        if (result.presetCount() != EXPECTED_PRESET_COUNT) {
            throw new IllegalStateException(
                    "平台预置方案数量自检失败：期望 " + EXPECTED_PRESET_COUNT
                            + " 套，实际 " + result.presetCount() + " 套");
        }
        log.info("启动自检：{} 套 PRESET 预置方案 0 阻断，数量校验通过", result.presetCount());
    }
}
