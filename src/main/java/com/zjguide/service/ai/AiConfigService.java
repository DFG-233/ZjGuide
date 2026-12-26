package com.zjguide.service.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.AiConfig;
import com.zjguide.domain.mapper.AiConfigDefaultMapper;
import com.zjguide.domain.mapper.AiConfigMapper;
import com.zjguide.service.ai.crypto.ApiKeyCipher;
import com.zjguide.service.ai.dto.AiConfigSaveRequest;
import com.zjguide.service.ai.dto.AiConfigTestResult;
import com.zjguide.service.ai.dto.AiConfigView;
import com.zjguide.service.ai.llm.LlmCallResult;
import com.zjguide.service.ai.llm.LlmException;
import com.zjguide.service.ai.llm.LlmRequest;
import com.zjguide.service.ai.llm.LlmTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * AI 供应商配置管理（FR-AD-08）。
 *
 * <p>密钥只以 AES-GCM 密文入库；对外视图只返回脱敏值，不暴露密文与明文。</p>
 */
@Service
public class AiConfigService {

    private static final Logger log = LoggerFactory.getLogger(AiConfigService.class);

    private static final int MAX_PROVIDER_LENGTH = 50;
    private static final int MAX_URL_LENGTH = 300;
    private static final int MAX_MODEL_LENGTH = 100;
    private static final int MAX_KEY_LENGTH = 500;
    private static final BigDecimal DEFAULT_TEMPERATURE = new BigDecimal("0.30");
    private static final int DEFAULT_TIMEOUT = 20;
    /**
     * 连通性测试的固定超时（D6）：只验证能不能通，不应让管理员等满调用超时。
     *
     * <p>注意：传输层会按「解析出的地址数 × 单地址连接超时 + 余量」放大整次调用预算
     * （A-1），因此多地址时实际耗时上限约为 7～9 秒，而不是恰好 5 秒。</p>
     */
    static final int TEST_TIMEOUT_SECONDS = 5;
    private static final String TEST_SYSTEM_PROMPT = "你是一个连通性测试助手。只回复 OK。";
    private static final String TEST_USER_PROMPT = "连通性测试";

    private final AiConfigMapper configMapper;
    private final AiConfigDefaultMapper defaultMapper;
    private final ApiKeyCipher apiKeyCipher;
    private final LlmTransport transport;

    public AiConfigService(AiConfigMapper configMapper, AiConfigDefaultMapper defaultMapper,
                           ApiKeyCipher apiKeyCipher, LlmTransport transport) {
        this.configMapper = configMapper;
        this.defaultMapper = defaultMapper;
        this.apiKeyCipher = apiKeyCipher;
        this.transport = transport;
    }

    /** 列出全部配置（按 id 升序），密钥字段脱敏。 */
    public List<AiConfigView> list() {
        return configMapper.selectList(new LambdaQueryWrapper<AiConfig>().orderByAsc(AiConfig::getId))
                .stream().map(this::toView).toList();
    }

    /** 新增配置。密钥必填并加密入库。 */
    @Transactional
    public AiConfigView create(AiConfigSaveRequest request) {
        AiConfig config = new AiConfig();
        applyAndValidate(request, config, true);
        // D3：没有任何默认配置时，首个配置自动设为默认，避免「配好了却不生效」
        boolean noDefaultYet = configMapper.selectCount(
                new LambdaQueryWrapper<AiConfig>().eq(AiConfig::getIsDefault, 1)) == 0;
        config.setIsDefault(noDefaultYet ? 1 : 0);
        configMapper.insert(config);
        return toView(config);
    }

    /** 加密主密钥是否已配置（D2）：供后台页面在保存前给出前置提示。 */
    public boolean isKeySecretConfigured() {
        return apiKeyCipher.isAvailable();
    }

    /** 编辑配置。apiKey 留空表示沿用原密文；clearKey=true 清空密钥。 */
    @Transactional
    public AiConfigView update(Long id, AiConfigSaveRequest request) {
        AiConfig config = requireById(id);
        boolean clearKey = request != null && Boolean.TRUE.equals(request.getClearKey());
        applyAndValidate(request, config, false);
        if (clearKey) {
            // updateById 默认忽略 null 字段，清空密钥需显式 set
            configMapper.update(null, new LambdaUpdateWrapper<AiConfig>()
                    .eq(AiConfig::getId, id)
                    .set(AiConfig::getApiKeyCipher, null)
                    .set(AiConfig::getProviderName, config.getProviderName())
                    .set(AiConfig::getBaseUrl, config.getBaseUrl())
                    .set(AiConfig::getModel, config.getModel())
                    .set(AiConfig::getTemperature, config.getTemperature())
                    .set(AiConfig::getTimeoutSeconds, config.getTimeoutSeconds()));
            config.setApiKeyCipher(null);
        } else {
            configMapper.updateById(config);
        }
        return toView(config);
    }

    /** 设为默认：事务内先清空其他默认再设置目标。 */
    @Transactional
    public AiConfigView setDefault(Long id) {
        AiConfig config = requireById(id);
        defaultMapper.clearDefaultExcept(id);
        config.setIsDefault(1);
        configMapper.updateById(config);
        return toView(config);
    }

    /** 删除配置。允许删除默认配置，删除后无默认记录时推荐自动走规则解析。 */
    @Transactional
    public void delete(Long id) {
        AiConfig config = requireById(id);
        configMapper.deleteById(config.getId());
    }

    /** 连通性测试：使用已保存配置发起最小请求，不写入调用日志。 */
    public AiConfigTestResult test(Long id) {
        AiConfig config = requireById(id);
        String model = config.getModel();
        String apiKey;
        try {
            apiKey = apiKeyCipher.decrypt(config.getApiKeyCipher());
        } catch (IllegalStateException ex) {
            return AiConfigTestResult.fail(0L, model, "密钥不可用：" + ex.getMessage());
        }
        if (!StringUtils.hasText(apiKey)) {
            return AiConfigTestResult.fail(0L, model, "未配置密钥，无法测试连接");
        }

        long startedAt = System.nanoTime();
        try {
            LlmCallResult result = transport.chat(new LlmRequest(
                    config.getBaseUrl(),
                    apiKey,
                    model,
                    config.getTemperature() == null ? 0.3 : config.getTemperature().doubleValue(),
                    TEST_TIMEOUT_SECONDS,
                    TEST_SYSTEM_PROMPT,
                    TEST_USER_PROMPT));
            long latency = result != null ? Math.max(0L, result.latencyMs()) : elapsedMillis(startedAt);
            return AiConfigTestResult.ok(latency, model);
        } catch (LlmException ex) {
            log.warn("AI 配置连通性测试失败：id={}, model={}, kind={}, status={}, message={}", 
                    id, model, ex.getFailureKind(), ex.getStatusCode(), ex.getMessage());
            return AiConfigTestResult.fail(elapsedMillis(startedAt), model,
                    StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "模型调用失败");
        } catch (RuntimeException ex) {
            log.warn("AI 配置连通性测试异常：id={}, model={}, type={}", id, model, ex.getClass().getSimpleName());
            return AiConfigTestResult.fail(elapsedMillis(startedAt), model, "测试失败：" + ex.getClass().getSimpleName());
        }
    }

    private void applyAndValidate(AiConfigSaveRequest request, AiConfig config, boolean creating) {
        if (request == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请求不能为空");
        }
        String provider = trim(request.getProviderName());
        if (!StringUtils.hasText(provider) || provider.length() > MAX_PROVIDER_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "供应商名称必填且不超过 " + MAX_PROVIDER_LENGTH + " 字");
        }
        String baseUrl = normalizeBaseUrl(request.getBaseUrl());
        String model = trim(request.getModel());
        if (!StringUtils.hasText(model) || model.length() > MAX_MODEL_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "模型名必填且不超过 " + MAX_MODEL_LENGTH + " 字");
        }
        BigDecimal temperature = request.getTemperature() == null ? DEFAULT_TEMPERATURE : request.getTemperature();
        if (temperature.signum() < 0 || temperature.compareTo(new BigDecimal("2")) > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "温度必须在 0 到 2 之间");
        }
        if (temperature.stripTrailingZeros().scale() > 2) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "温度最多保留 2 位小数");
        }
        temperature = temperature.setScale(2, RoundingMode.HALF_UP);
        int timeout = request.getTimeoutSeconds() == null ? DEFAULT_TIMEOUT : request.getTimeoutSeconds();
        if (timeout < 1 || timeout > 120) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "超时必须在 1 到 120 秒之间");
        }

        boolean clearKey = Boolean.TRUE.equals(request.getClearKey());
        String apiKey = request.getApiKey();
        boolean hasApiKey = StringUtils.hasText(apiKey);
        if (clearKey && hasApiKey) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "清空密钥与填写新密钥不能同时操作");
        }
        if (apiKey != null && !hasApiKey && !apiKey.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "API Key 不能只包含空白");
        }
        if (hasApiKey && apiKey.length() > MAX_KEY_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "API Key 不能超过 " + MAX_KEY_LENGTH + " 字");
        }
        if (creating && !hasApiKey) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "新增配置时必须填写 API Key");
        }

        config.setProviderName(provider);
        config.setBaseUrl(baseUrl);
        config.setModel(model);
        config.setTemperature(temperature);
        config.setTimeoutSeconds(timeout);

        if (clearKey) {
            config.setApiKeyCipher(null);
        } else if (hasApiKey) {
            if (!apiKeyCipher.isAvailable()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "未配置 AI_KEY_SECRET，无法加密保存 API Key；该环境变量需在启动应用前设置");
            }
            try {
                config.setApiKeyCipher(apiKeyCipher.encrypt(apiKey));
            } catch (IllegalStateException ex) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "API Key 加密失败，请检查 AI_KEY_SECRET 配置后重启应用");
            }
        }
    }

    private String normalizeBaseUrl(String raw) {
        String url = StringUtils.hasText(raw) ? raw.trim() : null;
        if (!StringUtils.hasText(url) || url.length() > MAX_URL_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "接口地址必填且不超过 " + MAX_URL_LENGTH + " 字");
        }
        String lower = url.toLowerCase();
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "接口地址必须以 http:// 或 https:// 开头");
        }
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.length() <= "https://".length() || url.trim().contains(" ")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "接口地址格式不正确");
        }
        return url;
    }

    private AiConfig requireById(Long id) {
        if (id == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "配置 id 不能为空");
        }
        AiConfig config = configMapper.selectById(id);
        if (config == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "配置不存在");
        }
        return config;
    }

    private AiConfigView toView(AiConfig config) {
        String maskedKey = "";
        boolean usable = false;
        if (StringUtils.hasText(config.getApiKeyCipher())) {
            try {
                String plain = apiKeyCipher.decrypt(config.getApiKeyCipher());
                if (StringUtils.hasText(plain)) {
                    maskedKey = mask(plain);
                    usable = true;
                } else {
                    maskedKey = "****";
                }
            } catch (IllegalStateException ex) {
                maskedKey = "****";
            }
        }
        return new AiConfigView(config.getId(), config.getProviderName(), config.getBaseUrl(),
                config.getModel(), maskedKey, usable, config.getTemperature(),
                config.getTimeoutSeconds(), config.getIsDefault());
    }

    /** 脱敏：长度 ≤ 8 只显示 ****；否则保留前 3 与后 4 位。 */
    static String mask(String plain) {
        if (plain == null || plain.length() <= 8) {
            return "****";
        }
        return plain.substring(0, 3) + "****" + plain.substring(plain.length() - 4);
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private long elapsedMillis(long startedAt) {
        long elapsedNanos = System.nanoTime() - startedAt;
        return elapsedNanos <= 0 ? 0L : elapsedNanos / 1_000_000L;
    }
}
