package com.zjguide.web.api;

import com.zjguide.common.ApiResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查：供团队确认服务与数据库连通。
 */
@RestController
@RequestMapping("/api")
public class HealthApi {

    private final JdbcTemplate jdbcTemplate;

    public HealthApi(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("time", LocalDateTime.now().toString());
        try {
            Integer count = jdbcTemplate.queryForObject("select count(*) from hardware", Integer.class);
            data.put("database", "UP");
            data.put("hardwareCount", count);
        } catch (Exception ex) {
            data.put("database", "DOWN");
            data.put("hardwareCount", null);
        }
        return ApiResponse.ok(data);
    }
}
