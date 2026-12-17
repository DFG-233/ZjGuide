package com.zjguide.service.ai.explain;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.domain.entity.AiConfig;
import com.zjguide.domain.mapper.AiConfigMapper;
import com.zjguide.engine.CandidateHardware;
import com.zjguide.engine.RecommendedBuild;
import com.zjguide.engine.Slot;
import com.zjguide.service.ai.AiPromptDefaults;
import com.zjguide.service.ai.AiPromptService;
import com.zjguide.service.ai.crypto.ApiKeyCipher;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.ai.llm.LlmCallResult;
import com.zjguide.service.ai.llm.LlmException;
import com.zjguide.service.ai.llm.LlmRequest;
import com.zjguide.service.ai.llm.LlmTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 选型解释服务（A04 / FR-AI-07）。
 *
 * <p>对 R04 产出的每套方案调用模型生成逐件理由，经 grounding 校验后替换模板；
 * 无配置、无密钥、调用失败或校验不通过时整段保留模板，不向用户抛异常。</p>
 */
@Service
public class AiExplainService {

    private static final Logger log = LoggerFactory.getLogger(AiExplainService.class);

    private final AiConfigMapper configMapper;
    private final ApiKeyCipher apiKeyCipher;
    private final LlmTransport transport;
    private final AiPromptService promptService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public AiExplainService(AiConfigMapper configMapper, ApiKeyCipher apiKeyCipher,
                            LlmTransport transport, AiPromptService promptService) {
        this.configMapper = configMapper;
        this.apiKeyCipher = apiKeyCipher;
        this.transport = transport;
        this.promptService = promptService;
    }

    /** 生成解释后的方案列表；任何方案不合格都保留模板并标记 fallback。 */
    public ExplainOutcome explain(AiRequirement requirement, List<RecommendedBuild> builds) {
        if (builds == null || builds.isEmpty()) {
            return new ExplainOutcome(List.of(), false);
        }
        AiConfig config = loadDefaultConfig();
        if (config == null) {
            return fallback(builds, "未配置默认模型");
        }
        String apiKey;
        try {
            apiKey = apiKeyCipher.decrypt(config.getApiKeyCipher());
        } catch (IllegalStateException ex) {
            return fallback(builds, "模型密钥不可用");
        }
        if (!StringUtils.hasText(apiKey)) {
            return fallback(builds, "未配置模型密钥");
        }

        String systemPrompt = resolveSystemPrompt();
        List<RecommendedBuild> result = new ArrayList<>(builds.size());
        boolean anyFallback = false;
        for (RecommendedBuild build : builds) {
            Map<Slot, String> generated = explainBuild(config, apiKey, systemPrompt, requirement, build);
            if (generated == null) {
                result.add(build);
                anyFallback = true;
                continue;
            }
            String error = ExplanationGrounding.validate(build, generated);
            if (error != null) {
                log.warn("选型解释未通过 grounding，回退模板：{}", error);
                result.add(build);
                anyFallback = true;
                continue;
            }
            EnumMap<Slot, String> merged = new EnumMap<>(Slot.class);
            merged.putAll(build.explanations());
            for (Map.Entry<Slot, String> entry : generated.entrySet()) {
                merged.put(entry.getKey(), entry.getValue().trim());
            }
            result.add(new RecommendedBuild(build.picks(), build.totalPrice(), build.score(),
                    build.compatResults(), merged, build.referencePriceCount()));
        }
        return new ExplainOutcome(List.copyOf(result), anyFallback);
    }

    private Map<Slot, String> explainBuild(AiConfig config, String apiKey, String systemPrompt,
                                           AiRequirement requirement, RecommendedBuild build) {
        String userPrompt;
        try {
            userPrompt = buildUserPrompt(requirement, build);
        } catch (Exception ex) {
            log.warn("构造解释请求失败：{}", ex.getClass().getSimpleName());
            return null;
        }
        String raw;
        try {
            LlmCallResult callResult = transport.chat(new LlmRequest(
                    config.getBaseUrl(),
                    apiKey,
                    config.getModel(),
                    config.getTemperature() == null ? 0.3 : config.getTemperature().doubleValue(),
                    config.getTimeoutSeconds() == null ? 20 : config.getTimeoutSeconds(),
                    systemPrompt,
                    userPrompt));
            raw = callResult == null ? null : callResult.content();
        } catch (LlmException ex) {
            log.warn("选型解释模型调用失败，回退模板：status={}, message={}",
                    ex.getStatusCode(), ex.getMessage());
            return null;
        } catch (RuntimeException ex) {
            log.warn("选型解释模型调用异常，回退模板：{}", ex.getClass().getSimpleName());
            return null;
        }
        Map<Slot, String> parsed = parseExplanations(raw);
        if (parsed == null) {
            log.warn("选型解释输出无法解析，回退模板");
        }
        return parsed;
    }

    private String buildUserPrompt(AiRequirement requirement, RecommendedBuild build) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (requirement != null) {
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("budget", requirement.getBudget());
            req.put("purpose", requirement.getPurpose() == null ? null : requirement.getPurpose().name());
            req.put("resolution", requirement.getResolution());
            req.put("withMonitor", requirement.getWithMonitor());
            payload.put("requirement", req);
        }
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("totalPrice", build.totalPrice());
        facts.put("score", build.score());
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map.Entry<Slot, CandidateHardware> entry : build.picks().entrySet()) {
            CandidateHardware pick = entry.getValue();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("slot", entry.getKey().name());
            item.put("label", entry.getKey().getLabel());
            item.put("brand", pick.brand());
            item.put("model", pick.model());
            item.put("price", pick.price());
            item.put("priceStatus", pick.priceStatus() == null ? null : pick.priceStatus().name());
            item.put("perfScore", pick.perfScore());
            item.put("templateExplanation", build.explanations().get(entry.getKey()));
            items.add(item);
        }
        facts.put("items", items);
        payload.put("facts", facts);
        return objectMapper.writeValueAsString(payload);
    }

    /** 解析模型输出：JSON 对象或“类目：理由”行；任何未知类目视为不合格返回 null。 */
    Map<Slot, String> parseExplanations(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String trimmed = raw.trim();
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) {
            try {
                JsonNode root = objectMapper.readTree(trimmed.substring(start, end + 1));
                if (root != null && root.isObject()) {
                    JsonNode target = root.has("explanations") && root.get("explanations").isObject()
                            ? root.get("explanations") : root;
                    EnumMap<Slot, String> map = new EnumMap<>(Slot.class);
                    var fields = target.fields();
                    while (fields.hasNext()) {
                        var field = fields.next();
                        Slot slot = resolveSlot(field.getKey());
                        JsonNode value = field.getValue();
                        if (slot == null || !value.isTextual() || !StringUtils.hasText(value.asText())) {
                            return null;
                        }
                        map.put(slot, value.asText().trim());
                    }
                    return map.isEmpty() ? null : map;
                }
            } catch (Exception ignored) {
                // 继续按行解析
            }
        }

        EnumMap<Slot, String> map = new EnumMap<>(Slot.class);
        for (String line : trimmed.split("\\r?\\n")) {
            if (!StringUtils.hasText(line)) {
                continue;
            }
            int cn = line.indexOf('：');
            int en = line.indexOf(':');
            int idx = cn < 0 ? en : (en < 0 ? cn : Math.min(cn, en));
            if (idx <= 0 || idx == line.length() - 1) {
                return null;
            }
            Slot slot = resolveSlot(line.substring(0, idx).trim());
            String reason = line.substring(idx + 1).trim();
            if (slot == null || !StringUtils.hasText(reason) || map.containsKey(slot)) {
                return null;
            }
            map.put(slot, reason);
        }
        return map.isEmpty() ? null : map;
    }

    private Slot resolveSlot(String key) {
        if (key == null) {
            return null;
        }
        String trimmed = key.trim();
        for (Slot slot : Slot.values()) {
            if (slot.name().equalsIgnoreCase(trimmed) || slot.getLabel().equals(trimmed)) {
                return slot;
            }
        }
        return null;
    }

    private String resolveSystemPrompt() {
        if (promptService == null) {
            return AiPromptDefaults.EXPLAIN;
        }
        try {
            String active = promptService.getActiveContent(AiPromptService.CODE_EXPLAIN);
            return StringUtils.hasText(active) ? active : AiPromptDefaults.EXPLAIN;
        } catch (RuntimeException ex) {
            log.warn("读取解释提示词失败，使用默认提示词：{}", ex.getClass().getSimpleName());
            return AiPromptDefaults.EXPLAIN;
        }
    }

    private AiConfig loadDefaultConfig() {
        return configMapper.selectOne(Wrappers.<AiConfig>lambdaQuery()
                .eq(AiConfig::getIsDefault, 1).last("limit 1"));
    }

    private ExplainOutcome fallback(List<RecommendedBuild> builds, String reason) {
        log.warn("选型解释回退模板：{}", reason);
        return new ExplainOutcome(List.copyOf(builds), true);
    }
}
