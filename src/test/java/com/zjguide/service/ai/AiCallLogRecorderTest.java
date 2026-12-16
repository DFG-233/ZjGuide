package com.zjguide.service.ai;

import com.zjguide.domain.entity.AiCallLog;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AiCallLogMapper;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.ai.dto.AiRequirement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 调用日志记录器测试（A05）。
 */
@SpringBootTest
@Transactional
class AiCallLogRecorderTest {

    @Autowired
    private AiCallLogRecorder recorder;

    @Autowired
    private AiCallLogMapper callLogMapper;

    @Autowired
    private AppUserMapper userMapper;

    private Long userId;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser();
        user.setUsername("log_test_user");
        user.setPasswordHash("x");
        user.setNickname("日志测试");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        userId = user.getId();
    }

    private AiCallLog latest() {
        List<AiCallLog> all = callLogMapper.selectList(null);
        return all.get(all.size() - 1);
    }

    @Test
    void shouldPersistAllFields() {
        AiRequirement req = new AiRequirement();
        req.setBudget(5000);
        req.setConfidence(0.9);
        recorder.record(userId, "5000办公", req, "test-model", 120, 345, "SUCCESS", null);

        AiCallLog log = latest();
        assertEquals(userId, log.getUserId());
        assertEquals("5000办公", log.getRequestText());
        assertTrue(log.getParsedJson().contains("5000"));
        assertEquals("test-model", log.getModel());
        assertEquals(120, log.getTokens());
        assertEquals(345, log.getLatencyMs());
        assertEquals("SUCCESS", log.getStatus());
        assertNull(log.getErrorMessage());
        assertNotNull(log.getCreatedAt());
    }

    @Test
    void shouldTruncateOversizedFields() {
        String longText = "x".repeat(650);
        recorder.record(userId, longText, null, "m", null, null, "FALLBACK", longText);

        AiCallLog log = latest();
        assertEquals(500, log.getRequestText().length());
        assertEquals(500, log.getErrorMessage().length());
    }

    @Test
    void legacyFourArgOverloadShouldStillInsert() {
        recorder.record(userId, "旧调用", new AiRequirement(), "SUCCESS");

        AiCallLog log = latest();
        assertNull(log.getModel());
        assertNull(log.getTokens());
        assertNull(log.getLatencyMs());
        assertEquals("SUCCESS", log.getStatus());
    }

    @Test
    void blankTextShouldUseStructuredPlaceholder() {
        recorder.record(userId, "   ", new AiRequirement(), null, null, null, "SUCCESS", null);

        assertEquals("[结构化需求提交]", latest().getRequestText());
    }
}
