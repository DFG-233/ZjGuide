package com.zjguide.service.ai.parser;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.zjguide.domain.entity.AiConfig;
import com.zjguide.domain.entity.AiPrompt;
import com.zjguide.domain.mapper.AiConfigMapper;
import com.zjguide.domain.mapper.AiPromptMapper;
import com.zjguide.service.ai.AiPromptService;
import com.zjguide.service.ai.Purpose;
import com.zjguide.service.ai.crypto.ApiKeyCipher;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.ai.llm.LlmCallResult;
import com.zjguide.service.ai.llm.LlmException;
import com.zjguide.service.ai.llm.LlmRequest;
import com.zjguide.service.ai.llm.LlmTransport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 模型解析测试。
 *
 * <p>用假的 {@link LlmTransport} 返回预设字符串，不发起真实网络请求。</p>
 */
@SpringBootTest
@Transactional
class LlmParserTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Autowired
    private AiConfigMapper configMapper;

    @Autowired
    private ApiKeyCipher realCipher;

    @Autowired
    private AiPromptMapper promptMapper;

    @Autowired
    private AiPromptService promptService;

    /** 让测试能设置加密密钥（真实实现从环境变量读，测试环境没有）。 */
    private ApiKeyCipher cipherWithSecret() {
        ApiKeyCipher c = new ApiKeyCipher(SECRET);
        return c;
    }

    private void saveDefaultConfig(String apiKeyPlain) {
        AiConfig config = new AiConfig();
        config.setProviderName("test");
        config.setBaseUrl("https://api.example.com");
        config.setModel("test-model");
        config.setApiKeyCipher(cipherWithSecret().encrypt(apiKeyPlain));
        config.setTemperature(new java.math.BigDecimal("0.3"));
        config.setTimeoutSeconds(20);
        config.setIsDefault(1);
        configMapper.insert(config);
    }

    /** 构造使用指定 transport 的解析器（无 tokens/延迟元数据的便捷写法）。 */
    private LlmParser parserWith(Function<LlmRequest, String> behavior) {
        return parserWithCall(request -> new LlmCallResult(behavior.apply(request), null, 0L));
    }

    private LlmParser parserWithCall(Function<LlmRequest, LlmCallResult> behavior) {
        return parserWithCallAndPrompt(behavior, promptService);
    }

    private LlmParser parserWithCallAndPrompt(Function<LlmRequest, LlmCallResult> behavior,
                                              AiPromptService promptSvc) {
        LlmTransport transport = behavior::apply;
        return new LlmParser(configMapper, cipherWithSecret(), transport, promptSvc);
    }

    // ---------- 无配置 / 无密钥：不应发起调用 ----------

    @Test
    void noConfigShouldReturnEmptyWithoutCallingModel() {
        LlmParser parser = parserWith(req -> {
            throw new AssertionError("无配置时不应调用模型");
        });

        assertTrue(parser.parse("5000办公电脑").isEmpty());
    }

    @Test
    void configWithoutApiKeyShouldReturnEmpty() {
        AiConfig config = new AiConfig();
        config.setProviderName("nokey");
        config.setBaseUrl("https://api.example.com");
        config.setModel("m");
        config.setApiKeyCipher(null);
        config.setIsDefault(1);
        configMapper.insert(config);

        LlmParser parser = parserWith(req -> {
            throw new AssertionError("无密钥时不应调用模型");
        });

        assertTrue(parser.parse("5000办公").isEmpty());
    }

    // ---------- 正常解析 ----------

    @Test
    void validJsonShouldBeParsed() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> """
                {"budget":5000,"purpose":"OFFICE","resolution":"FHD",
                 "withMonitor":true,"brandPreference":null,"confidence":0.95}
                """);

        Optional<AiRequirement> result = parser.parse("5000办公1080p");

        assertTrue(result.isPresent());
        assertEquals(5000, result.get().getBudget());
        assertEquals(Purpose.OFFICE, result.get().getPurpose());
        assertEquals("FHD", result.get().getResolution());
        assertEquals(0.95, result.get().getConfidence());
    }

    @Test
    void jsonWrappedInCodeBlockShouldBeParsed() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> """
                ```json
                {"budget":8000,"purpose":"GAMING","confidence":0.9}
                ```
                """);

        Optional<AiRequirement> result = parser.parse("8000打游戏");

        assertTrue(result.isPresent());
        assertEquals(8000, result.get().getBudget());
        assertEquals(Purpose.GAMING, result.get().getPurpose());
    }

    // ---------- 异常与非法输出 ----------

    @Test
    void invalidJsonShouldReturnEmpty() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> "我不太确定你的需求");

        assertTrue(parser.parse("随便配").isEmpty());
    }

    @Test
    void nonObjectJsonShouldReturnEmpty() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> "[1,2,3]");

        assertTrue(parser.parse("测试").isEmpty());
    }

    @Test
    void transportExceptionShouldReturnEmpty() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> {
            throw new LlmException("模拟超时", 0, null);
        });

        assertTrue(parser.parse("5000办公").isEmpty(), "调用失败应返回 empty 以便回退");
    }

    @Test
    void httpErrorShouldReturnEmpty() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> {
            throw new LlmException("401", 401, null);
        });

        assertTrue(parser.parse("5000办公").isEmpty());
    }

    // ---------- 字段校验 ----------

    @Test
    void outOfRangeBudgetShouldBeDiscardedButOthersKept() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> """
                {"budget":999999,"purpose":"OFFICE","confidence":0.8}
                """);

        Optional<AiRequirement> result = parser.parse("办公");

        assertTrue(result.isPresent(), "整体不应失败");
        assertNull(result.get().getBudget(), "越界预算应被丢弃");
        assertEquals(Purpose.OFFICE, result.get().getPurpose(), "其他字段应保留");
    }

    @Test
    void invalidPurposeShouldFallBackToGeneral() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> """
                {"budget":5000,"purpose":"UNKNOWN_VALUE","confidence":0.8}
                """);

        Optional<AiRequirement> result = parser.parse("测试");

        assertTrue(result.isPresent());
        assertEquals(Purpose.GENERAL, result.get().getPurpose());
    }

    @Test
    void invalidResolutionShouldBeNull() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> """
                {"budget":5000,"purpose":"OFFICE","resolution":"8K","confidence":0.8}
                """);

        Optional<AiRequirement> result = parser.parse("测试");

        assertTrue(result.isPresent());
        assertNull(result.get().getResolution());
    }

    @Test
    void confidenceOutOfRangeShouldBeClamped() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> """
                {"budget":5000,"purpose":"OFFICE","confidence":1.8}
                """);

        Optional<AiRequirement> result = parser.parse("测试");

        assertTrue(result.isPresent());
        assertEquals(1.0, result.get().getConfidence());
    }

    @Test
    void emptyResponseShouldReturnEmpty() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> "");

        assertTrue(parser.parse("测试").isEmpty());
    }

    // ---------- A07 提示词读取 ----------

    @Test
    void defaultPromptShouldBeUsedWhenNoActivePromptExists() {
        clearActivePrompts();
        saveDefaultConfig("sk-test");
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        LlmParser parser = parserWithCall(req -> {
            captured.set(req);
            return new LlmCallResult("{\"budget\":5000,\"purpose\":\"OFFICE\",\"confidence\":0.9}", null, 0L);
        });

        parser.parseOutcome("5000办公");

        assertEquals(LlmParser.SYSTEM_PROMPT.trim(), captured.get().systemPrompt().trim());
    }

    @Test
    void activeCustomPromptShouldBePassedToTransport() {
        saveDefaultConfig("sk-test");
        String custom = "自定义解析提示词：只输出 JSON，包含 budget 与 purpose 字段。";
        promptMapper.update(null, new LambdaUpdateWrapper<AiPrompt>()
                .eq(AiPrompt::getCode, "PARSE")
                .set(AiPrompt::getEnabled, 0));
        AiPrompt prompt = new AiPrompt();
        prompt.setCode("PARSE");
        prompt.setVersion(999);
        prompt.setContent(custom);
        prompt.setEnabled(1);
        promptMapper.insert(prompt);
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        LlmParser parser = parserWithCall(req -> {
            captured.set(req);
            return new LlmCallResult("{\"budget\":5000,\"purpose\":\"OFFICE\",\"confidence\":0.9}", null, 0L);
        });

        parser.parseOutcome("5000办公");

        assertEquals(custom, captured.get().systemPrompt());
    }

    @Test
    void rollbackShouldUseNewlyActivatedPrompt() {
        saveDefaultConfig("sk-test");
        String v1 = "旧解析提示词：只输出 JSON，包含 budget 与 purpose 字段。";
        String v2 = "新解析提示词：只输出 JSON，包含 budget 与 purpose 与 confidence 字段。";
        promptMapper.update(null, new LambdaUpdateWrapper<AiPrompt>()
                .eq(AiPrompt::getCode, "PARSE")
                .set(AiPrompt::getEnabled, 0));
        AiPrompt p1 = insertPrompt("PARSE", 901, v1, 0);
        insertPrompt("PARSE", 902, v2, 1);
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        LlmParser parser = parserWithCall(req -> {
            captured.set(req);
            return new LlmCallResult("{\"budget\":5000,\"purpose\":\"OFFICE\",\"confidence\":0.9}", null, 0L);
        });

        parser.parseOutcome("5000办公");
        assertEquals(v2, captured.get().systemPrompt());

        promptService.enable(p1.getId());
        parser.parseOutcome("5000办公");
        assertEquals(v1, captured.get().systemPrompt());
    }

    @Test
    void promptReadFailureShouldFallbackToDefaultPrompt() {
        saveDefaultConfig("sk-test");
        AiPromptService broken = new AiPromptService(null);
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        LlmParser parser = parserWithCallAndPrompt(req -> {
            captured.set(req);
            return new LlmCallResult("{\"budget\":5000,\"purpose\":\"OFFICE\",\"confidence\":0.9}", null, 0L);
        }, broken);

        parser.parseOutcome("5000办公");

        assertEquals(LlmParser.SYSTEM_PROMPT.trim(), captured.get().systemPrompt().trim());
    }

    private void clearActivePrompts() {
        promptMapper.update(null, new LambdaUpdateWrapper<AiPrompt>()
                .eq(AiPrompt::getCode, "PARSE")
                .set(AiPrompt::getEnabled, 0));
    }

    private AiPrompt insertPrompt(String code, int version, String content, int enabled) {
        AiPrompt prompt = new AiPrompt();
        prompt.setCode(code);
        prompt.setVersion(version);
        prompt.setContent(content);
        prompt.setEnabled(enabled);
        promptMapper.insert(prompt);
        return prompt;
    }

    // ---------- A05 调用元数据 ----------

    @Test
    void noConfigOutcomeShouldCarryReason() {
        LlmParser parser = parserWith(req -> {
            throw new AssertionError("无配置时不应调用模型");
        });

        LlmParseOutcome outcome = parser.parseOutcome("5000办公电脑");

        assertTrue(outcome.requirement().isEmpty());
        assertNull(outcome.model());
        assertNull(outcome.tokens());
        assertNull(outcome.latencyMs());
        assertEquals("未配置默认模型", outcome.errorMessage());
    }

    @Test
    void noKeyOutcomeShouldCarryReason() {
        saveDefaultConfig("sk-test");
        LlmParser parser = new LlmParser(configMapper, new ApiKeyCipher(""), req -> {
            throw new AssertionError("无可用密钥时不应调用模型");
        });

        LlmParseOutcome outcome = parser.parseOutcome("5000办公");

        assertTrue(outcome.requirement().isEmpty());
        assertNull(outcome.model());
        assertEquals("模型密钥不可用", outcome.errorMessage());
    }

    @Test
    void successfulOutcomeShouldCarryModelTokensAndLatency() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWithCall(req -> new LlmCallResult(
                "{\"budget\":5000,\"purpose\":\"OFFICE\",\"confidence\":0.9}", 120, 345L));

        LlmParseOutcome outcome = parser.parseOutcome("5000办公");

        assertTrue(outcome.requirement().isPresent());
        assertEquals("test-model", outcome.model());
        assertEquals(120, outcome.tokens());
        assertEquals(345, outcome.latencyMs());
        assertNull(outcome.errorMessage());
    }

    @Test
    void invalidJsonOutcomeShouldKeepCallMetadataAndReason() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWithCall(req -> new LlmCallResult("我不是 JSON", 80, 210L));

        LlmParseOutcome outcome = parser.parseOutcome("测试");

        assertTrue(outcome.requirement().isEmpty());
        assertEquals("test-model", outcome.model());
        assertEquals(80, outcome.tokens());
        assertEquals(210, outcome.latencyMs());
        assertEquals("模型返回非法 JSON", outcome.errorMessage());
    }

    @Test
    void transportExceptionOutcomeShouldCarryModelLatencyAndReason() {
        saveDefaultConfig("sk-test");
        LlmParser parser = parserWith(req -> {
            throw new LlmException("模型返回 HTTP 401", 401, null);
        });

        LlmParseOutcome outcome = parser.parseOutcome("5000办公");

        assertTrue(outcome.requirement().isEmpty());
        assertEquals("test-model", outcome.model());
        assertNull(outcome.tokens());
        assertTrue(outcome.latencyMs() != null && outcome.latencyMs() >= 0);
        assertEquals("模型返回 HTTP 401", outcome.errorMessage());
    }
}
