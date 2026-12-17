package com.zjguide.service.ai.explain;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zjguide.domain.entity.AiConfig;
import com.zjguide.domain.entity.AiPrompt;
import com.zjguide.domain.mapper.AiConfigMapper;
import com.zjguide.domain.mapper.AiPromptMapper;
import com.zjguide.engine.CandidateHardware;
import com.zjguide.engine.RecommendedBuild;
import com.zjguide.engine.Slot;
import com.zjguide.service.ai.AiPromptService;
import com.zjguide.service.ai.Purpose;
import com.zjguide.service.ai.crypto.ApiKeyCipher;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.ai.llm.LlmCallResult;
import com.zjguide.service.ai.llm.LlmException;
import com.zjguide.service.ai.llm.LlmRequest;
import com.zjguide.service.ai.llm.LlmTransport;
import com.zjguide.service.price.PriceStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class AiExplainServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Autowired
    private AiConfigMapper configMapper;

    @Autowired
    private AiPromptMapper promptMapper;

    private AiExplainService service(Function<LlmRequest, String> behavior) {
        AiPromptService promptService = new AiPromptService(promptMapper);
        LlmTransport transport = req -> new LlmCallResult(behavior.apply(req), 10, 50L);
        return new AiExplainService(configMapper, new ApiKeyCipher(SECRET), transport, promptService);
    }

    private void saveDefaultConfig() {
        AiConfig config = new AiConfig();
        config.setProviderName("test");
        config.setBaseUrl("https://api.example.com");
        config.setModel("test-model");
        config.setApiKeyCipher(new ApiKeyCipher(SECRET).encrypt("sk-test"));
        config.setTemperature(new BigDecimal("0.3"));
        config.setTimeoutSeconds(20);
        config.setIsDefault(1);
        configMapper.insert(config);
    }

    private AiRequirement requirement() {
        AiRequirement r = new AiRequirement();
        r.setBudget(5000);
        r.setPurpose(Purpose.GAMING);
        r.setConfidence(0.9);
        return r;
    }

    private RecommendedBuild build() {
        EnumMap<Slot, CandidateHardware> picks = new EnumMap<>(Slot.class);
        picks.put(Slot.CPU, new CandidateHardware(1L, Slot.CPU, "AMD", "Ryzen 7 7700X3D",
                BigDecimal.valueOf(2000), PriceStatus.FRESH, 95, false));
        picks.put(Slot.GPU, new CandidateHardware(2L, Slot.GPU, "NVIDIA", "RTX 4060",
                BigDecimal.valueOf(2500), PriceStatus.FRESH, 70, false));
        return new RecommendedBuild(picks, BigDecimal.valueOf(4500), 88.0, List.of(),
                Map.of(Slot.CPU, "cpu-template", Slot.GPU, "gpu-template"), 0);
    }

    @Test
    void validModelExplanationShouldReplaceTemplates() {
        saveDefaultConfig();
        String raw = "{\"CPU\":\"AMD Ryzen 7 7700X3D 性能强。\",\"GPU\":\"RTX 4060 预算内稳定。\"}";
        ExplainOutcome outcome = service(req -> raw).explain(requirement(), List.of(build()));

        assertFalse(outcome.fallback());
        assertEquals("AMD Ryzen 7 7700X3D 性能强。", outcome.builds().get(0).explanations().get(Slot.CPU));
        assertEquals("RTX 4060 预算内稳定。", outcome.builds().get(0).explanations().get(Slot.GPU));
    }

    @Test
    void unknownModelShouldFallbackWholeBuild() {
        saveDefaultConfig();
        String raw = "{\"CPU\":\"AMD Ryzen 7 7700X3D 性能强。\",\"GPU\":\"RTX 4090 性能更强。\"}";
        ExplainOutcome outcome = service(req -> raw).explain(requirement(), List.of(build()));

        assertTrue(outcome.fallback());
        assertEquals("cpu-template", outcome.builds().get(0).explanations().get(Slot.CPU));
        assertEquals("gpu-template", outcome.builds().get(0).explanations().get(Slot.GPU));
    }

    @Test
    void lineFormatShouldBeAccepted() {
        saveDefaultConfig();
        String raw = "CPU：AMD Ryzen 7 7700X3D 性能强\nGPU：RTX 4060 预算内稳定";
        ExplainOutcome outcome = service(req -> raw).explain(requirement(), List.of(build()));

        assertFalse(outcome.fallback());
        assertEquals("AMD Ryzen 7 7700X3D 性能强", outcome.builds().get(0).explanations().get(Slot.CPU));
    }

    @Test
    void invalidJsonShouldFallback() {
        saveDefaultConfig();
        ExplainOutcome outcome = service(req -> "不是 JSON 也不是行").explain(requirement(), List.of(build()));

        assertTrue(outcome.fallback());
        assertEquals("cpu-template", outcome.builds().get(0).explanations().get(Slot.CPU));
    }

    @Test
    void transportErrorShouldFallback() {
        saveDefaultConfig();
        AiPromptService promptService = new AiPromptService(promptMapper);
        LlmTransport transport = req -> { throw new LlmException("模型返回 HTTP 401", 401, null); };
        AiExplainService svc = new AiExplainService(configMapper, new ApiKeyCipher(SECRET), transport, promptService);

        ExplainOutcome outcome = svc.explain(requirement(), List.of(build()));

        assertTrue(outcome.fallback());
        assertEquals("cpu-template", outcome.builds().get(0).explanations().get(Slot.CPU));
    }

    @Test
    void noConfigShouldFallbackWithoutCallingModel() {
        AiPromptService promptService = new AiPromptService(promptMapper);
        LlmTransport transport = req -> { throw new AssertionError("无配置时不应调用模型"); };
        AiExplainService svc = new AiExplainService(configMapper, new ApiKeyCipher(SECRET), transport, promptService);

        ExplainOutcome outcome = svc.explain(requirement(), List.of(build()));

        assertTrue(outcome.fallback());
    }

    @Test
    void activeExplainPromptShouldBeSent() {
        saveDefaultConfig();
        promptMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AiPrompt>()
                .eq(AiPrompt::getCode, "EXPLAIN").set(AiPrompt::getEnabled, 0));
        AiPrompt prompt = new AiPrompt();
        prompt.setCode("EXPLAIN");
        prompt.setVersion(99);
        prompt.setContent("自定义解释提示词：输出 JSON 解释。");
        prompt.setEnabled(1);
        promptMapper.insert(prompt);
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        ExplainOutcome outcome = service(req -> {
            captured.set(req);
            return "{\"CPU\":\"AMD Ryzen 7 7700X3D 性能强。\",\"GPU\":\"RTX 4060 预算内稳定。\"}";
        }).explain(requirement(), List.of(build()));

        assertFalse(outcome.fallback());
        assertEquals("自定义解释提示词：输出 JSON 解释。", captured.get().systemPrompt());
    }
}
