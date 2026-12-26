package com.zjguide.service.ai.parser;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.domain.entity.AiConfig;
import com.zjguide.domain.mapper.AiConfigMapper;
import com.zjguide.service.ai.AiPromptService;
import com.zjguide.service.ai.Purpose;
import com.zjguide.service.ai.crypto.ApiKeyCipher;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.ai.llm.LlmCallResult;
import com.zjguide.service.ai.llm.LlmException;
import com.zjguide.service.ai.llm.LlmRequest;
import com.zjguide.service.ai.llm.LlmTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Optional;

/**
 * 基于大模型的需求解析。
 *
 * <p>失败时<strong>返回 empty</strong>，由上层（AiRecommendationService）回退到
 * {@link RuleBasedParser}。本类内部不吞掉错误也不上抛，保持契约清晰。</p>
 *
 * <h2>什么时候直接用规则解析</h2>
 * <ul>
 *   <li>没有 ai_config 记录</li>
 *   <li>没有 is_default = 1 的配置</li>
 *   <li>密钥为空或无法解密</li>
 *   <li>未配置 AI_KEY_SECRET 环境变量</li>
 * </ul>
 * <p>满足任一条件即返回 empty，不发起网络请求。</p>
 */
@Component
public class LlmParser {

    private static final Logger log = LoggerFactory.getLogger(LlmParser.class);

    /** 解析用的默认系统提示词；未启用自定义 PARSE 提示词时使用。 */
    static final String SYSTEM_PROMPT = """
            你是一个装机需求解析器。从用户描述中提取字段，只输出 JSON，不要任何解释文字。

            输出格式：
            {
              "budget": 整数或 null,
              "purpose": "OFFICE" 或 "GAMING" 或 "EDITING" 或 "GENERAL",
              "resolution": "FHD" 或 "2K" 或 "4K" 或 null,
              "withMonitor": true 或 false,
              "brandPreference": 字符串或 null,
              "confidence": 0 到 1 之间的小数
            }

            规则：
            - 用户没提到的字段必须返回 null，禁止猜测或填入默认值
            - 显卡型号（如 4060、3060、1660）不是预算
            - 用途不明确时用 GENERAL
            - confidence 表示你对解析结果的把握程度
            """;

    private final AiConfigMapper configMapper;
    private final ApiKeyCipher apiKeyCipher;
    private final LlmTransport transport;
    private final AiPromptService promptService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public LlmParser(AiConfigMapper configMapper, ApiKeyCipher apiKeyCipher, LlmTransport transport) {
        this(configMapper, apiKeyCipher, transport, null);
    }

    @Autowired
    public LlmParser(AiConfigMapper configMapper, ApiKeyCipher apiKeyCipher, LlmTransport transport,
                     AiPromptService promptService) {
        this.configMapper = configMapper;
        this.apiKeyCipher = apiKeyCipher;
        this.transport = transport;
        this.promptService = promptService;
    }

    /**
     * 用模型解析需求（兼容便捷方法）。
     *
     * @return 解析结果；任何原因无法完成时返回 empty
     */
    public Optional<AiRequirement> parse(String text) {
        return parseOutcome(text).requirement();
    }

    /**
     * 用模型解析需求并返回调用元数据，供调用日志使用。
     */
    public LlmParseOutcome parseOutcome(String text) {
        if (!StringUtils.hasText(text)) {
            return LlmParseOutcome.failed(null, null, null, "输入为空");
        }

        Optional<AiConfig> configOpt = loadDefaultConfig();
        if (configOpt.isEmpty()) {
            return LlmParseOutcome.failed(null, null, null, "未配置默认模型");
        }
        AiConfig config = configOpt.get();

        String apiKey;
        try {
            apiKey = apiKeyCipher.decrypt(config.getApiKeyCipher());
        } catch (IllegalStateException ex) {
            log.warn("无法解密 API Key，回退到规则解析：{}", ex.getMessage());
            return LlmParseOutcome.failed(null, null, null, "模型密钥不可用");
        }
        if (!StringUtils.hasText(apiKey)) {
            return LlmParseOutcome.failed(null, null, null, "未配置模型密钥");
        }

        String systemPrompt = resolveSystemPrompt();
        long startedAt = System.nanoTime();
        LlmCallResult callResult;
        try {
            callResult = transport.chat(new LlmRequest(
                    config.getBaseUrl(),
                    apiKey,
                    config.getModel(),
                    config.getTemperature() == null ? 0.3 : config.getTemperature().doubleValue(),
                    config.getTimeoutSeconds() == null ? 20 : config.getTimeoutSeconds(),
                    systemPrompt,
                    text));
        } catch (LlmException ex) {
            // 只记录状态码与消息，异常本身不含密钥
            log.warn("模型调用失败，回退到规则解析：status={}, message={}",
                    ex.getStatusCode(), ex.getMessage());
            return LlmParseOutcome.failed(config.getModel(), null, (int) elapsedMillis(startedAt),
                    safeErrorMessage(ex.getMessage(), "模型调用失败"));
        }

        Integer latencyMs = (int) Math.max(0L, callResult.latencyMs());
        Optional<AiRequirement> validated = validate(callResult.content(), text);
        if (validated.isEmpty()) {
            return LlmParseOutcome.failed(config.getModel(), callResult.tokens(), latencyMs, "模型返回非法 JSON");
        }
        return LlmParseOutcome.success(validated.get(), config.getModel(), callResult.tokens(), latencyMs);
    }

    /**
     * 默认模型当前是否可用：存在 is_default=1 的配置，且密钥可解密、非空。
     *
     * <p>用于 X-1：用户确认结构化需求后不再经过模型解析，但若模型不可用，
     * 最终方案与解释仍只能走规则/模板，响应应继续标记为降级。</p>
     */
    public boolean isModelAvailable() {
        Optional<AiConfig> configOpt = loadDefaultConfig();
        if (configOpt.isEmpty()) {
            return false;
        }
        try {
            String apiKey = apiKeyCipher.decrypt(configOpt.get().getApiKeyCipher());
            return StringUtils.hasText(apiKey);
        } catch (IllegalStateException ex) {
            return false;
        }
    }

    /** 读取启用中的 PARSE 提示词；未注入提示词服务或读取失败时使用默认提示词。 */
    private String resolveSystemPrompt() {
        if (promptService == null) {
            return SYSTEM_PROMPT;
        }
        try {
            String active = promptService.getActiveContent(AiPromptService.CODE_PARSE);
            return StringUtils.hasText(active) ? active : SYSTEM_PROMPT;
        } catch (RuntimeException ex) {
            log.warn("读取解析提示词失败，使用默认提示词：{}", ex.getClass().getSimpleName());
            return SYSTEM_PROMPT;
        }
    }

    /**
     * 校验模型输出。
     *
     * <p>三步：能否解析 JSON → 字段类型 → 取值范围。
     * 第一二步失败整体放弃；第三步只丢弃越界字段，保留其余。</p>
     */
    Optional<AiRequirement> validate(String raw, String originalText) {
        if (!StringUtils.hasText(raw)) {
            return Optional.empty();
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(extractJson(raw));
        } catch (Exception ex) {
            log.warn("模型返回内容不是合法 JSON，回退到规则解析");
            return Optional.empty();
        }
        if (root == null || !root.isObject()) {
            log.warn("模型返回的 JSON 不是对象，回退到规则解析");
            return Optional.empty();
        }

        AiRequirement requirement = new AiRequirement();
        requirement.setExtraNote(originalText.trim());

        // 预算：越界则置 null，其余字段照常使用
        Integer budget = readBudget(root.get("budget"));
        if (budget != null) {
            requirement.setBudget(budget);
        }

        requirement.setPurpose(readPurpose(root.get("purpose")));
        requirement.setResolution(readResolution(root.get("resolution")));
        requirement.setWithMonitor(readBoolean(root.get("withMonitor")));
        requirement.setBrandPreference(readText(root.get("brandPreference")));
        requirement.setConfidence(readConfidence(root.get("confidence")));

        return Optional.of(requirement);
    }

    private Optional<AiConfig> loadDefaultConfig() {
        AiConfig config = configMapper.selectOne(
                Wrappers.<AiConfig>lambdaQuery().eq(AiConfig::getIsDefault, 1).last("limit 1"));
        return Optional.ofNullable(config);
    }

    private long elapsedMillis(long startedAt) {
        long elapsedNanos = System.nanoTime() - startedAt;
        if (elapsedNanos <= 0) {
            return 0L;
        }
        return elapsedNanos / 1_000_000L;
    }

    private String safeErrorMessage(String message, String fallback) {
        if (!StringUtils.hasText(message)) {
            return fallback;
        }
        String trimmed = message.trim();
        return trimmed.length() > 500 ? trimmed.substring(0, 500) : trimmed;
    }

    /** 模型有时会把 JSON 包在代码块里，这里剥离出来。 */
    private String extractJson(String raw) {
        String trimmed = raw.trim();
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1);
        }
        return trimmed;
    }

    private Integer readBudget(JsonNode node) {
        if (node == null || !node.isNumber()) {
            return null;
        }
        int value = node.asInt();
        // 明显不合理时丢弃该字段，而不是整体失败
        if (value < 1000 || value > 200000) {
            log.warn("模型返回的预算超出合理区间，已忽略：{}", value);
            return null;
        }
        return value;
    }

    private Purpose readPurpose(JsonNode node) {
        if (node == null || !node.isTextual()) {
            return Purpose.GENERAL;
        }
        try {
            return Purpose.valueOf(node.asText().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return Purpose.GENERAL;
        }
    }

    private String readResolution(JsonNode node) {
        if (node == null || !node.isTextual()) {
            return null;
        }
        String value = node.asText().trim().toUpperCase();
        return ("FHD".equals(value) || "2K".equals(value) || "4K".equals(value)) ? value : null;
    }

    private Boolean readBoolean(JsonNode node) {
        if (node == null || node.isNull()) {
            return Boolean.TRUE;
        }
        return node.asBoolean(true);
    }

    private String readText(JsonNode node) {
        if (node == null || node.isNull() || !node.isTextual()) {
            return null;
        }
        String value = node.asText().trim();
        return value.isEmpty() ? null : value;
    }

    private Double readConfidence(JsonNode node) {
        if (node == null || !node.isNumber()) {
            return 0.5;
        }
        double value = node.asDouble();
        if (value < 0) {
            return 0.0;
        }
        if (value > 1) {
            return 1.0;
        }
        return value;
    }
}
