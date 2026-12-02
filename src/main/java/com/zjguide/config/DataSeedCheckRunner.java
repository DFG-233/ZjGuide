package com.zjguide.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 启动数据自检。
 *
 * <p>按需求 NFR-04：平台预置方案必须 0 阻断，不通过则应拒绝启动。
 * 当前骨架尚无兼容引擎与预置方案，因此仅统计硬件数量并记录日志；
 * 接入兼容引擎后需在此补充「20 套预置方案 0 阻断」校验，校验失败抛出异常阻止启动。</p>
 */
@Component
public class DataSeedCheckRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeedCheckRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public DataSeedCheckRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer hardwareCount = jdbcTemplate.queryForObject(
                "select count(*) from hardware where status = 1", Integer.class);
        log.info("启动自检：在售硬件 {} 个", hardwareCount);
    }
}
