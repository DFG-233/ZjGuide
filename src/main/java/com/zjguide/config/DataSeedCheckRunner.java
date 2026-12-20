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
 * 丙线负责方案能力与兼容自检，预置数据导入由乙线 B05 负责；当前数据未导入时不阻断启动，
 * 仅记录告警；已导入的 PRESET 方案逐套校验，存在 BLOCK 时抛异常阻止启动。</p>
 */
@Component
public class DataSeedCheckRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeedCheckRunner.class);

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
        if (result.presetCount() == 0) {
            log.warn("启动自检：未发现 PRESET 预置方案，跳过 0 阻断校验（数据导入由乙线 B05 负责）");
            return;
        }
        if (result.blockedCount() > 0) {
            String details = result.blocked().stream()
                    .limit(5)
                    .map(b -> b.buildId() + " " + b.title() + "：" + String.join("；", b.blockMessages()))
                    .collect(Collectors.joining(" | "));
            throw new IllegalStateException(
                    "平台预置方案自检失败：" + result.blockedCount() + " 套存在阻断项；" + details);
        }
        log.info("启动自检：{} 套 PRESET 预置方案 0 阻断", result.presetCount());
    }
}
