package com.zjguide.service.ai;

import com.zjguide.common.BusinessException;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AiCallLogMapper;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.ai.dto.AiRecommendRequest;
import com.zjguide.service.ai.dto.AiRecommendResponse;
import com.zjguide.service.ai.dto.AiRequirement;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 推荐服务测试（A01 桩实现）。
 */
@SpringBootTest
@Transactional
class AiRecommendationServiceTest {

    @Autowired
    private AiRecommendationService service;

    @Autowired
    private AiCallLogMapper callLogMapper;

    @Autowired
    private AppUserMapper userMapper;

    /** 创建真实用户，避免 ai_call_log 的外键约束失败。 */
    private Long createUser() {
        AppUser u = new AppUser();
        u.setUsername("ai_test_user");
        u.setPasswordHash("x");
        u.setNickname("测试");
        u.setRole("USER");
        u.setStatus(1);
        userMapper.insert(u);
        return u.getId();
    }

    private Long userId;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        userId = createUser();
    }

    private AiRecommendResponse call(Long userId, String text) {
        AiRecommendRequest req = new AiRecommendRequest();
        req.setText(text);
        return service.recommend(userId, req);
    }

    // ---------- 解析 ----------

    @Test
    void shouldParseBudgetAndPurpose() {
        AiRequirement r = service.parse("我想配一个5000块钱以内办公电脑");

        assertEquals(5000, r.getBudget());
        assertEquals(Purpose.OFFICE, r.getPurpose());
        assertTrue(r.isComplete(), "预算与用途都有，应视为信息完整");
    }

    @Test
    void shouldParseBudgetWithUnit() {
        assertEquals(8000, service.parse("8000左右打游戏").getBudget());
        assertEquals(10000, service.parse("1万预算做剪辑").getBudget());
        assertEquals(6000, service.parse("6千块的电脑").getBudget());
    }

    @Test
    void shouldNotMistakeModelNumberAsBudget() {
        // 4060 是显卡型号，不是预算
        AiRequirement r = service.parse("想要4060显卡");
        assertNull(r.getBudget(), "4060 低于 1000 的下限，不应识别为预算");
    }

    @Test
    void shouldParsePurpose() {
        assertEquals(Purpose.OFFICE, service.parse("办公用").getPurpose());
        assertEquals(Purpose.GAMING, service.parse("打游戏").getPurpose());
        assertEquals(Purpose.EDITING, service.parse("视频剪辑").getPurpose());
        assertEquals(Purpose.GENERAL, service.parse("随便配一台").getPurpose());
    }

    @Test
    void shouldParseResolution() {
        assertEquals("4K", service.parse("4K显示器").getResolution());
        assertEquals("2K", service.parse("2k分辨率").getResolution());
        assertEquals("FHD", service.parse("1080p就行").getResolution());
        assertNull(service.parse("普通显示器").getResolution());
    }

    @Test
    void shouldDetectMonitorPreference() {
        assertTrue(service.parse("需要显示器").getWithMonitor());
        assertFalse(service.parse("不要显示器").getWithMonitor());
    }

    // ---------- 补全检测 ----------

    @Test
    void vagueInputShouldRequireMoreInfo() {
        AiRecommendResponse resp = call(userId, "配个电脑");

        assertEquals(AiRecommendResponse.Stage.NEED_MORE_INFO, resp.getStage());
        assertTrue(resp.getRequirement().getMissingFields().contains("budget"));
        assertTrue(resp.getRequirement().getMissingFields().contains("purpose"));
    }

    @Test
    void onlyBudgetShouldStillRequirePurpose() {
        AiRecommendResponse resp = call(userId, "预算5000");

        assertEquals(AiRecommendResponse.Stage.NEED_MORE_INFO, resp.getStage());
        assertTrue(resp.getRequirement().getMissingFields().contains("purpose"));
        assertFalse(resp.getRequirement().getMissingFields().contains("budget"));
    }

    @Test
    void completeInputShouldReturnConfirmed() {
        AiRecommendResponse resp = call(userId, "5000以内办公电脑，带显示器");

        assertEquals(AiRecommendResponse.Stage.CONFIRMED, resp.getStage());
        assertTrue(resp.getRequirement().isComplete());
    }

    @Test
    void emptyTextShouldRequireBudgetAndPurpose() {
        AiRecommendResponse resp = call(userId, "   ");

        assertEquals(AiRecommendResponse.Stage.NEED_MORE_INFO, resp.getStage());
        assertEquals(2, resp.getRequirement().getMissingFields().size());
    }

    // ---------- 确认后生成 ----------

    @Test
    void confirmedRequirementShouldProceedToRecommended() {
        AiRecommendRequest req = new AiRecommendRequest();
        AiRequirement r = new AiRequirement();
        r.setBudget(5000);
        r.setPurpose(Purpose.OFFICE);
        r.setConfidence(1.0);
        req.setRequirement(r);

        AiRecommendResponse resp = service.recommend(userId, req);

        assertEquals(AiRecommendResponse.Stage.RECOMMENDED, resp.getStage());
        assertFalse(resp.isFallback(), "A01 阶段不应降级");
    }

    @Test
    void nullUserShouldBeRejected() {
        assertThrows(BusinessException.class, () -> call(null, "5000办公"));
    }

    // ---------- 日志 ----------

    @Test
    void anonymousCallShouldNotWriteLog() {
        long before = callLogMapper.selectCount(null);

        // 直接调用 recorder，模拟匿名场景
        // （推荐接口本身会抛异常，不会走到这里）
        AiCallLogRecorder recorder = new AiCallLogRecorder(callLogMapper);
        recorder.record(null, "匿名请求", new AiRequirement(), "SUCCESS");

        assertEquals(before, callLogMapper.selectCount(null),
                "匿名请求不得写入调用日志");
    }

    @Test
    void confirmedCallShouldWriteLog() {
        long before = callLogMapper.selectCount(null);

        AiRecommendRequest req = new AiRecommendRequest();
        AiRequirement r = new AiRequirement();
        r.setBudget(5000);
        r.setPurpose(Purpose.OFFICE);
        r.setConfidence(1.0);
        req.setRequirement(r);
        req.setText("5000办公");
        service.recommend(userId, req);

        long after = callLogMapper.selectCount(null);
        assertEquals(before + 1, after, "确认生成后应写入一条调用日志");
    }
}
