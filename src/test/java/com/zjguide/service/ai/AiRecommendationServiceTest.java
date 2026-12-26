package com.zjguide.service.ai;

import com.zjguide.common.BusinessException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zjguide.domain.entity.AiCallLog;
import com.zjguide.domain.entity.AiConfig;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AiCallLogMapper;
import com.zjguide.domain.mapper.AiConfigMapper;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.ai.crypto.ApiKeyCipher;
import com.zjguide.service.ai.dto.AiRecommendRequest;
import com.zjguide.service.ai.dto.AiRecommendResponse;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.ai.llm.LlmCallResult;
import com.zjguide.service.ai.llm.LlmException;
import com.zjguide.service.ai.llm.LlmRequest;
import com.zjguide.service.ai.llm.LlmTransport;
import com.zjguide.service.ai.parser.LlmParser;
import com.zjguide.service.ai.parser.ParseResult;
import com.zjguide.service.ai.parser.RuleBasedParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 推荐服务测试（A01 桩实现 + A02 解析 + A03 降级）。
 */
@SpringBootTest
@Transactional
class AiRecommendationServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Autowired
    private AiRecommendationService service;

    @Autowired
    private AiCallLogRecorder callLogRecorder;

    @Autowired
    private RuleBasedParser ruleBasedParser;

    @Autowired
    private AiCallLogMapper callLogMapper;

    @Autowired
    private AiConfigMapper configMapper;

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

    @BeforeEach
    void setUp() {
        userId = createUser();
    }

    private AiRecommendResponse call(Long userId, String text) {
        AiRecommendRequest req = new AiRecommendRequest();
        req.setText(text);
        return service.recommend(userId, req);
    }

    private AiRequirement parse(String text) {
        return service.parse(text).requirement();
    }

    private ApiKeyCipher cipherWithSecret() {
        return new ApiKeyCipher(SECRET);
    }

    private void saveDefaultConfig() {
        AiConfig config = new AiConfig();
        config.setProviderName("test");
        config.setBaseUrl("https://api.example.com");
        config.setModel("test-model");
        config.setApiKeyCipher(cipherWithSecret().encrypt("sk-test"));
        config.setTemperature(new BigDecimal("0.3"));
        config.setTimeoutSeconds(20);
        config.setIsDefault(1);
        configMapper.insert(config);
    }

    private AiRecommendationService serviceWithTransport(Function<LlmRequest, String> behavior) {
        return serviceWithCallResult(req -> new LlmCallResult(behavior.apply(req), null, 0L));
    }

    private AiRecommendationService serviceWithCallResult(Function<LlmRequest, LlmCallResult> behavior) {
        LlmTransport transport = behavior::apply;
        LlmParser parser = new LlmParser(configMapper, cipherWithSecret(), transport);
        return new AiRecommendationService(callLogRecorder, parser, ruleBasedParser);
    }

    private AiCallLog latestLog() {
        return callLogMapper.selectOne(Wrappers.<AiCallLog>lambdaQuery()
                .orderByDesc(AiCallLog::getId).last("limit 1"));
    }

    // ---------- 解析 ----------

    @Test
    void shouldParseBudgetAndPurpose() {
        AiRequirement r = parse("我想配一个5000块钱以内办公电脑");

        assertEquals(5000, r.getBudget());
        assertEquals(Purpose.OFFICE, r.getPurpose());
        assertTrue(r.isComplete(), "预算与用途都有，应视为信息完整");
    }

    @Test
    void shouldParseBudgetWithUnit() {
        assertEquals(8000, parse("8000左右打游戏").getBudget());
        assertEquals(10000, parse("1万预算做剪辑").getBudget());
        assertEquals(6000, parse("6千块的电脑").getBudget());
    }

    @Test
    void shouldNotMistakeModelNumberAsBudget() {
        // 4060 是显卡型号，不是预算
        AiRequirement r = parse("想要4060显卡");
        assertNull(r.getBudget(), "4060 低于 1000 的下限，不应识别为预算");
    }

    @Test
    void shouldParsePurpose() {
        assertEquals(Purpose.OFFICE, parse("办公用").getPurpose());
        assertEquals(Purpose.GAMING, parse("打游戏").getPurpose());
        assertEquals(Purpose.EDITING, parse("视频剪辑").getPurpose());
        assertEquals(Purpose.GENERAL, parse("随便配一台").getPurpose());
    }

    @Test
    void shouldParseResolution() {
        assertEquals("4K", parse("4K显示器").getResolution());
        assertEquals("2K", parse("2k分辨率").getResolution());
        assertEquals("FHD", parse("1080p就行").getResolution());
        assertNull(parse("普通显示器").getResolution());
    }

    @Test
    void shouldDetectMonitorPreference() {
        assertTrue(parse("需要显示器").getWithMonitor());
        assertFalse(parse("不要显示器").getWithMonitor());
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
        assertFalse(resp.isFallback(), "空文本没有进入模型解析，不应算作模型降级");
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
        // X-1：确认阶段不再经过模型解析，但当前环境无可用默认模型，
        // 方案与解释仍走规则/模板，响应应继续标记为降级。
        assertTrue(resp.isFallback(), "无可用模型时确认阶段也应标记降级");
    }

    /** X-1：有可用默认模型时，确认阶段不应误标降级。 */
    @Test
    void confirmedRequirementWithAvailableModelShouldNotMarkFallback() {
        saveDefaultConfig();
        // 用带密钥的解析器构造服务：测试环境未配置 AI_KEY_SECRET，自动注入的解析器无法解密
        AiRecommendationService svc = serviceWithTransport(req -> "{}");
        AiRecommendRequest req = new AiRecommendRequest();
        AiRequirement r = new AiRequirement();
        r.setBudget(5000);
        r.setPurpose(Purpose.OFFICE);
        r.setConfidence(1.0);
        req.setRequirement(r);

        AiRecommendResponse resp = svc.recommend(userId, req);

        assertEquals(AiRecommendResponse.Stage.RECOMMENDED, resp.getStage());
        assertFalse(resp.isFallback(), "有可用模型时确认阶段不应标记降级");
    }

    @Test
    void nullUserShouldBeRejected() {
        assertThrows(BusinessException.class, () -> call(null, "5000办公"));
    }

    // ---------- A03 降级 ----------

    @Test
    void noModelConfigShouldMarkFallback() {
        AiRecommendResponse resp = call(userId, "5000以内办公电脑，带显示器");

        assertEquals(AiRecommendResponse.Stage.CONFIRMED, resp.getStage());
        assertTrue(resp.isFallback(), "无模型配置时应走规则解析并标记 fallback");
        assertEquals(5000, resp.getRequirement().getBudget());
    }

    @Test
    void fallbackShouldStillRequireMissingInfo() {
        AiRecommendResponse resp = call(userId, "配个电脑");

        assertEquals(AiRecommendResponse.Stage.NEED_MORE_INFO, resp.getStage());
        assertTrue(resp.isFallback());
        assertTrue(resp.getRequirement().getMissingFields().contains("budget"));
        assertTrue(resp.getRequirement().getMissingFields().contains("purpose"));
    }

    @Test
    void validModelOutputShouldNotMarkFallback() {
        saveDefaultConfig();
        AiRecommendationService svc = serviceWithTransport(req ->
                "{\"budget\":7000,\"purpose\":\"GAMING\",\"confidence\":0.95}");
        AiRecommendRequest req = new AiRecommendRequest();
        req.setText("7000打游戏");

        AiRecommendResponse resp = svc.recommend(userId, req);

        assertEquals(AiRecommendResponse.Stage.CONFIRMED, resp.getStage());
        assertFalse(resp.isFallback(), "模型解析成功不应标记降级");
        assertEquals(7000, resp.getRequirement().getBudget());
        assertEquals(Purpose.GAMING, resp.getRequirement().getPurpose());
    }

    @Test
    void invalidModelJsonShouldFallbackWithFlag() {
        saveDefaultConfig();
        AiRecommendationService svc = serviceWithTransport(req -> "我不是 JSON");
        AiRecommendRequest req = new AiRecommendRequest();
        req.setText("8000左右打游戏");

        AiRecommendResponse resp = svc.recommend(userId, req);

        assertTrue(resp.isFallback());
        assertEquals(8000, resp.getRequirement().getBudget());
        assertEquals(Purpose.GAMING, resp.getRequirement().getPurpose());
    }

    @Test
    void timeoutShouldFallbackWithFlag() {
        saveDefaultConfig();
        AiRecommendationService svc = serviceWithTransport(req -> {
            throw new LlmException("模拟超时", 0, null);
        });
        AiRecommendRequest req = new AiRecommendRequest();
        req.setText("5000以内办公电脑");

        AiRecommendResponse resp = svc.recommend(userId, req);

        assertTrue(resp.isFallback());
        assertEquals(5000, resp.getRequirement().getBudget());
    }

    @Test
    void httpErrorsShouldFallbackWithFlag() {
        saveDefaultConfig();
        for (int status : new int[]{401, 429, 500}) {
            AiRecommendationService svc = serviceWithTransport(req -> {
                throw new LlmException("HTTP " + status, status, null);
            });
            AiRecommendRequest req = new AiRecommendRequest();
            req.setText("5000以内办公电脑");

            AiRecommendResponse resp = svc.recommend(userId, req);

            assertTrue(resp.isFallback(), "HTTP " + status + " 应降级");
            assertEquals(5000, resp.getRequirement().getBudget());
        }
    }

    @Test
    void undecryptableKeyShouldFallbackWithoutCallingModel() {
        saveDefaultConfig();
        LlmParser parser = new LlmParser(configMapper, new ApiKeyCipher(""), req -> {
            throw new AssertionError("无可用密钥时不应调用模型");
        });
        AiRecommendationService svc = new AiRecommendationService(callLogRecorder, parser, ruleBasedParser);
        AiRecommendRequest req = new AiRecommendRequest();
        req.setText("5000以内办公电脑");

        AiRecommendResponse resp = svc.recommend(userId, req);

        assertTrue(resp.isFallback());
        assertEquals(5000, resp.getRequirement().getBudget());
    }

    @Test
    void parseResultShouldExposeFallbackFlag() {
        ParseResult result = service.parse("5000以内办公电脑");

        assertTrue(result.fallback());
        assertEquals(5000, result.requirement().getBudget());
    }

    // ---------- 日志 ----------

    @Test
    void anonymousCallShouldNotWriteLog() {
        long before = callLogMapper.selectCount(null);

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

    // ---------- A05 调用日志字段 ----------

    @Test
    void needMoreInfoRequestShouldWriteFallbackLog() {
        long before = callLogMapper.selectCount(null);
        AiRecommendResponse resp = call(userId, "配个电脑");

        assertEquals(AiRecommendResponse.Stage.NEED_MORE_INFO, resp.getStage());
        assertEquals(before + 1, callLogMapper.selectCount(null));
        AiCallLog log = latestLog();
        assertEquals("FALLBACK", log.getStatus());
        assertEquals("未配置默认模型", log.getErrorMessage());
        assertNull(log.getModel());
        assertNull(log.getTokens());
        assertNull(log.getLatencyMs());
        assertTrue(log.getParsedJson() != null && log.getParsedJson().contains("budget"));
    }

    @Test
    void confirmedRequestShouldWriteFallbackLog() {
        call(userId, "5000以内办公电脑，带显示器");

        AiCallLog log = latestLog();
        assertEquals("FALLBACK", log.getStatus());
        assertEquals("未配置默认模型", log.getErrorMessage());
        assertTrue(log.getParsedJson().contains("5000"));
    }

    @Test
    void modelSuccessShouldWriteTokensAndLatency() {
        saveDefaultConfig();
        AiRecommendationService svc = serviceWithCallResult(req -> new LlmCallResult(
                "{\"budget\":7000,\"purpose\":\"GAMING\",\"confidence\":0.95}", 150, 420L));
        AiRecommendRequest req = new AiRecommendRequest();
        req.setText("7000打游戏");
        svc.recommend(userId, req);

        AiCallLog log = latestLog();
        assertEquals("SUCCESS", log.getStatus());
        assertEquals("test-model", log.getModel());
        assertEquals(150, log.getTokens());
        assertEquals(420, log.getLatencyMs());
        assertNull(log.getErrorMessage());
        assertTrue(log.getParsedJson().contains("GAMING"));
    }

    @Test
    void modelFailureShouldWriteFallbackLogWithModelLatencyAndReason() {
        saveDefaultConfig();
        AiRecommendationService svc = serviceWithTransport(req -> {
            throw new LlmException("模型返回 HTTP 401", 401, null);
        });
        AiRecommendRequest req = new AiRecommendRequest();
        req.setText("5000以内办公电脑");
        svc.recommend(userId, req);

        AiCallLog log = latestLog();
        assertEquals("FALLBACK", log.getStatus());
        assertEquals("test-model", log.getModel());
        assertNull(log.getTokens());
        assertTrue(log.getLatencyMs() != null);
        assertEquals("模型返回 HTTP 401", log.getErrorMessage());
    }

    @Test
    void confirmedStructuredRequestShouldWriteSuccessLogWithoutModelMetadata() {
        AiRecommendRequest req = new AiRecommendRequest();
        AiRequirement r = new AiRequirement();
        r.setBudget(5000);
        r.setPurpose(Purpose.OFFICE);
        r.setConfidence(1.0);
        req.setRequirement(r);
        service.recommend(userId, req);

        AiCallLog log = latestLog();
        assertEquals("SUCCESS", log.getStatus());
        assertNull(log.getModel());
        assertNull(log.getTokens());
        assertNull(log.getLatencyMs());
        assertNull(log.getErrorMessage());
    }
}
