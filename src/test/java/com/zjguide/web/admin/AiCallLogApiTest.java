package com.zjguide.web.admin;

import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AiCallLog;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AiCallLogMapper;
import com.zjguide.domain.mapper.AppUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AI 调用日志管理接口测试（A05）：权限、分页筛选与汇总统计。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiCallLogApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private AiCallLogMapper callLogMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession userSession;
    private MockHttpSession adminSession;
    private Long adminId;

    @BeforeEach
    void setUp() {
        AppUser normal = new AppUser();
        normal.setUsername("loguser");
        normal.setPasswordHash(passwordEncoder.encode("secret123"));
        normal.setNickname("loguser");
        normal.setRole("USER");
        normal.setStatus(1);
        userMapper.insert(normal);
        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, normal.getId());

        AppUser admin = new AppUser();
        admin.setUsername("logadmin");
        admin.setPasswordHash(passwordEncoder.encode("secret123"));
        admin.setNickname("logadmin");
        admin.setRole("ADMIN");
        admin.setStatus(1);
        userMapper.insert(admin);
        adminId = admin.getId();
        adminSession = new MockHttpSession();
        adminSession.setAttribute(SessionKeys.LOGIN_USER_ID, admin.getId());
    }

    private void insertLog(String status, String model, Integer tokens, Integer latency, LocalDateTime createdAt) {
        AiCallLog log = new AiCallLog();
        log.setUserId(adminId);
        log.setRequestText("5000办公");
        log.setStatus(status);
        log.setModel(model);
        log.setTokens(tokens);
        log.setLatencyMs(latency);
        log.setCreatedAt(createdAt);
        callLogMapper.insert(log);
    }

    @Test
    void anonymousShouldReturn401() throws Exception {
        mockMvc.perform(get("/admin/api/ai-logs"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/api/ai-logs/stats"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void normalUserShouldReturn403() throws Exception {
        mockMvc.perform(get("/admin/api/ai-logs").session(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/api/ai-logs/stats").session(userSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminListShouldOrderByCreatedAtDescAndSupportFilters() throws Exception {
        LocalDateTime base = LocalDateTime.now().minusHours(3).withNano(0);
        insertLog("FALLBACK", null, null, null, base);
        insertLog("SUCCESS", "model-a", 100, 300, base.plusMinutes(1));
        insertLog("FAILED", "model-a", null, 50, base.plusMinutes(2));

        mockMvc.perform(get("/admin/api/ai-logs")
                        .session(adminSession)
                        .param("status", "SUCCESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].model").value("model-a"))
                .andExpect(jsonPath("$.data.records[0].tokens").value(100));

        mockMvc.perform(get("/admin/api/ai-logs")
                        .session(adminSession)
                        .param("model", "model-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(2))
                .andExpect(jsonPath("$.data.records[0].status").value("FAILED"))
                .andExpect(jsonPath("$.data.records[1].status").value("SUCCESS"));
    }

    @Test
    void invalidStatusOrSizeShouldReturn400() throws Exception {
        mockMvc.perform(get("/admin/api/ai-logs")
                        .session(adminSession)
                        .param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/admin/api/ai-logs")
                        .session(adminSession)
                        .param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statsShouldSummarizeCountsRateLatencyAndTokens() throws Exception {
        LocalDateTime base = LocalDateTime.now().minusHours(2).withNano(0);
        insertLog("SUCCESS", "model-a", 100, 300, base);
        insertLog("SUCCESS", "model-a", 200, 500, base.plusMinutes(1));
        insertLog("FALLBACK", "model-a", null, 100, base.plusMinutes(2));
        insertLog("FAILED", null, null, 50, base.plusMinutes(3));

        mockMvc.perform(get("/admin/api/ai-logs/stats")
                        .session(adminSession)
                        .param("from", base.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))
                        .param("to", base.plusMinutes(5).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.fallbackCount").value(1))
                .andExpect(jsonPath("$.data.failedCount").value(1))
                .andExpect(jsonPath("$.data.successRate").value(0.5))
                .andExpect(jsonPath("$.data.avgLatencyMs").value(237.5))
                .andExpect(jsonPath("$.data.totalTokens").value(300))
                .andExpect(jsonPath("$.data.modelCallCount").value(3));
    }

    @Test
    void statsWithNoLogsShouldReturnZeroAndNullLatency() throws Exception {
        LocalDateTime farFuture = LocalDateTime.now().plusYears(1).withNano(0);
        String from = farFuture.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        mockMvc.perform(get("/admin/api/ai-logs/stats")
                        .session(adminSession)
                        .param("from", from))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.successRate").value(0.0))
                .andExpect(jsonPath("$.data.avgLatencyMs").doesNotExist())
                .andExpect(jsonPath("$.data.totalTokens").value(0));
    }
}
