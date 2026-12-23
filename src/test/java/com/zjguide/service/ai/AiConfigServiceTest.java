package com.zjguide.service.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zjguide.common.BusinessException;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 配置管理服务测试（A06）。
 */
@SpringBootTest
@Transactional
class AiConfigServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Autowired
    private AiConfigMapper configMapper;

    @Autowired
    private AiConfigDefaultMapper defaultMapper;

    private AiConfigService serviceWithTransport(LlmTransport transport) {
        ApiKeyCipher cipher = new ApiKeyCipher(SECRET);
        return new AiConfigService(configMapper, defaultMapper, cipher, transport);
    }

    private AiConfigSaveRequest request(String key) {
        AiConfigSaveRequest req = new AiConfigSaveRequest();
        req.setProviderName("deepseek");
        req.setBaseUrl("https://api.deepseek.com/");
        req.setModel("deepseek-chat");
        req.setApiKey(key);
        req.setTemperature(new BigDecimal("0.30"));
        req.setTimeoutSeconds(20);
        return req;
    }

    private AiConfigService service() {
        return serviceWithTransport(req -> new LlmCallResult("OK", 10, 5L));
    }

    @Test
    void createShouldEncryptKeyAndMaskInView() {
        AiConfigView view = service().create(request("sk-1234567890abcdef"));

        AiConfig saved = configMapper.selectById(view.id());
        assertNotNull(saved.getApiKeyCipher());
        assertNotEquals("sk-1234567890abcdef", saved.getApiKeyCipher());
        assertEquals("https://api.deepseek.com", saved.getBaseUrl());
        // D3：库内没有默认配置时，首个配置自动设为默认
        assertEquals(1, saved.getIsDefault());
        assertEquals("sk-****cdef", view.maskedKey());
        assertTrue(view.keyUsable());
    }

    /** D3：已有默认配置时，新增配置不抢默认。 */
    @Test
    void secondConfigShouldNotBecomeDefault() {
        AiConfigService svc = service();
        AiConfigView first = svc.create(request("sk-1234567890abcdef"));
        AiConfigView second = svc.create(request("sk-abcdefghijklmnop"));

        assertEquals(1, configMapper.selectById(first.id()).getIsDefault());
        assertEquals(0, configMapper.selectById(second.id()).getIsDefault());
    }

    /** D3：删除唯一的默认配置后，再新增仍会自动成为默认。 */
    @Test
    void createAfterDefaultDeletedShouldBecomeDefaultAgain() {
        AiConfigService svc = service();
        AiConfigView first = svc.create(request("sk-1234567890abcdef"));
        svc.delete(first.id());

        AiConfigView next = svc.create(request("sk-abcdefghijklmnop"));

        assertEquals(1, configMapper.selectById(next.id()).getIsDefault());
    }

    @Test
    void listShouldReturnMaskedViews() {
        AiConfigService svc = service();
        svc.create(request("short"));

        List<AiConfigView> views = svc.list();
        assertEquals(1, views.size());
        assertEquals("****", views.get(0).maskedKey());
    }

    @Test
    void updateWithoutKeyShouldKeepExistingCipher() {
        AiConfigService svc = service();
        AiConfigView created = svc.create(request("sk-1234567890abcdef"));
        String cipherBefore = configMapper.selectById(created.id()).getApiKeyCipher();

        AiConfigSaveRequest update = request(null);
        update.setModel("new-model");
        AiConfigView updated = svc.update(created.id(), update);

        assertEquals(cipherBefore, configMapper.selectById(created.id()).getApiKeyCipher());
        assertEquals("new-model", updated.model());
    }

    @Test
    void updateWithNewKeyShouldReencrypt() {
        AiConfigService svc = service();
        AiConfigView created = svc.create(request("sk-1234567890abcdef"));
        String cipherBefore = configMapper.selectById(created.id()).getApiKeyCipher();

        AiConfigView updated = svc.update(created.id(), request("sk-ffffffff9999"));

        assertNotEquals(cipherBefore, configMapper.selectById(created.id()).getApiKeyCipher());
        assertEquals("sk-****9999", updated.maskedKey());
    }

    @Test
    void clearKeyShouldRemoveCipher() {
        AiConfigService svc = service();
        AiConfigView created = svc.create(request("sk-1234567890abcdef"));
        AiConfigSaveRequest update = request(null);
        update.setClearKey(true);

        AiConfigView updated = svc.update(created.id(), update);

        assertNull(configMapper.selectById(created.id()).getApiKeyCipher());
        assertEquals("", updated.maskedKey());
        assertFalse(updated.keyUsable());
    }

    @Test
    void clearKeyWithNewKeyShouldBeRejected() {
        AiConfigSaveRequest update = request("sk-1234567890abcdef");
        update.setClearKey(true);

        assertThrows(BusinessException.class, () -> service().create(update));
    }

    @Test
    void setDefaultShouldLeaveOnlyOneDefault() {
        AiConfigService svc = service();
        AiConfigView first = svc.create(request("sk-1234567890abcdef"));
        AiConfigView second = svc.create(request("sk-1234567890abcdef"));
        svc.setDefault(first.id());
        svc.setDefault(second.id());

        List<AiConfig> defaults = configMapper.selectList(
                Wrappers.<AiConfig>lambdaQuery().eq(AiConfig::getIsDefault, 1));
        assertEquals(1, defaults.size());
        assertEquals(second.id(), defaults.get(0).getId());
    }

    @Test
    void deleteShouldRemoveConfig() {
        AiConfigService svc = service();
        AiConfigView created = svc.create(request("sk-1234567890abcdef"));
        svc.setDefault(created.id());

        svc.delete(created.id());

        assertNull(configMapper.selectById(created.id()));
    }

    @Test
    void invalidInputsShouldBeRejected() {
        AiConfigService svc = service();
        AiConfigSaveRequest badUrl = request("sk-1234567890abcdef");
        badUrl.setBaseUrl("ftp://bad");
        assertThrows(BusinessException.class, () -> svc.create(badUrl));

        AiConfigSaveRequest badTemp = request("sk-1234567890abcdef");
        badTemp.setTemperature(new BigDecimal("2.01"));
        assertThrows(BusinessException.class, () -> svc.create(badTemp));

        AiConfigSaveRequest badTimeout = request("sk-1234567890abcdef");
        badTimeout.setTimeoutSeconds(121);
        assertThrows(BusinessException.class, () -> svc.create(badTimeout));
    }

    @Test
    void createWithoutKeyShouldBeRejected() {
        assertThrows(BusinessException.class, () -> service().create(request(null)));
    }

    @Test
    void testConnectionSuccessShouldReturnLatencyAndModel() {
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        LlmTransport transport = req -> {
            captured.set(req);
            return new LlmCallResult("OK", 5, 123L);
        };
        AiConfigService svc = serviceWithTransport(transport);
        AiConfigView created = svc.create(request("sk-1234567890abcdef"));

        AiConfigTestResult result = svc.test(created.id());

        assertTrue(result.success());
        assertEquals(123L, result.latencyMs());
        assertEquals("deepseek-chat", result.model());
        assertEquals("sk-1234567890abcdef", captured.get().apiKey());
        assertEquals("https://api.deepseek.com", captured.get().baseUrl());
        // D6：连通性测试使用固定 5 秒超时，不沿用调用超时（配置里是 20）
        assertEquals(5, captured.get().timeoutSeconds());
    }

    /** D2：加密主密钥是否配置可被页面查询。 */
    @Test
    void keySecretConfiguredFlagShouldFollowCipher() {
        assertTrue(service().isKeySecretConfigured());

        AiConfigService noSecret = new AiConfigService(
                configMapper, defaultMapper, new ApiKeyCipher(""), req -> new LlmCallResult("OK", 1, 1L));
        assertFalse(noSecret.isKeySecretConfigured());
    }

    @Test
    void testConnectionFailureShouldNotLeakKey() {
        AiConfigService svc = serviceWithTransport(req -> {
            throw new LlmException("模型返回 HTTP 401", 401, null);
        });
        AiConfigView created = svc.create(request("sk-1234567890abcdef"));

        AiConfigTestResult result = svc.test(created.id());

        assertFalse(result.success());
        assertTrue(result.message().contains("HTTP 401"));
        assertFalse(result.message().contains("sk-1234567890abcdef"));
    }

    @Test
    void testConnectionWithoutKeyShouldFailWithoutCallingModel() {
        LlmTransport transport = req -> {
            throw new AssertionError("无密钥不应调用模型");
        };
        AiConfigService svc = serviceWithTransport(transport);
        AiConfigView created = svc.create(request("sk-1234567890abcdef"));
        AiConfigSaveRequest update = request(null);
        update.setClearKey(true);
        svc.update(created.id(), update);

        AiConfigTestResult result = svc.test(created.id());

        assertFalse(result.success());
        assertTrue(result.message().contains("密钥"));
    }
}
