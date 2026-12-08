package com.zjguide.service.ai.crypto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * API Key 的 AES-GCM 加解密。
 *
 * <p>需求 NFR-03 要求「ApiKey AES-GCM 加密且不落日志」。
 * ai_config.api_key_cipher 存的就是本类产出的密文。</p>
 *
 * <h2>密钥来源</h2>
 * <p>从环境变量 {@code AI_KEY_SECRET} 读取，不写进配置文件，避免随仓库泄露。
 * 未配置时：应用可以正常启动（走规则解析），但无法加解密 Key。</p>
 *
 * <h2>存储格式</h2>
 * <p>{@code Base64(IV) : Base64(密文)}。每次加密使用随机 IV，
 * 因此同一明文两次加密得到不同密文。</p>
 */
@Component
public class ApiKeyCipher {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyCipher.class);

    /** GCM 推荐 IV 长度（字节）。 */
    private static final int IV_LENGTH = 12;
    /** GCM 认证标签长度（位）。 */
    private static final int TAG_LENGTH_BITS = 128;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    /** 分隔符，两侧各一段 Base64。 */
    private static final String SEPARATOR = ":";

    private final SecureRandom random = new SecureRandom();
    private final String secret;

    public ApiKeyCipher(@Value("${zjguide.ai.key-secret:}") String secret) {
        this.secret = secret;
        if (!StringUtils.hasText(secret)) {
            log.warn("未配置环境变量 AI_KEY_SECRET，API Key 加解密不可用。"
                    + "AI 功能将始终使用规则解析，如需接入模型请配置该变量。");
        }
    }

    /** 是否可用（已配置密钥且长度合法）。 */
    public boolean isAvailable() {
        return hasValidSecret();
    }

    /**
     * 加密明文密钥。
     *
     * @param plainText 明文 API Key
     * @return Base64(IV):Base64(密文)
     * @throws IllegalStateException 未配置密钥时
     */
    public String encrypt(String plainText) {
        if (!hasValidSecret()) {
            throw new IllegalStateException("未配置 AI_KEY_SECRET，无法加密 API Key");
        }
        if (plainText == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, keySpec(), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            Base64.Encoder encoder = Base64.getEncoder();
            return encoder.encodeToString(iv) + SEPARATOR + encoder.encodeToString(encrypted);
        } catch (Exception ex) {
            // 只记录类型，绝不记录明文
            throw new IllegalStateException("加密 API Key 失败：" + ex.getClass().getSimpleName(), ex);
        }
    }

    /**
     * 解密密文。
     *
     * @param stored Base64(IV):Base64(密文)
     * @return 明文 API Key；入参为空时返回 null
     * @throws IllegalStateException 未配置密钥或密文被篡改
     */
    public String decrypt(String stored) {
        if (!StringUtils.hasText(stored)) {
            return null;
        }
        if (!hasValidSecret()) {
            throw new IllegalStateException("未配置 AI_KEY_SECRET，无法解密 API Key");
        }
        try {
            int idx = stored.indexOf(SEPARATOR);
            if (idx <= 0) {
                throw new IllegalArgumentException("密文格式不正确");
            }
            Base64.Decoder decoder = Base64.getDecoder();
            byte[] iv = decoder.decode(stored.substring(0, idx));
            byte[] cipherText = decoder.decode(stored.substring(idx + 1));

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, keySpec(), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] plain = cipher.doFinal(cipherText);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            // GCM 认证失败也走这里，说明密钥不对或密文被改过
            throw new IllegalStateException("解密 API Key 失败：" + ex.getClass().getSimpleName(), ex);
        }
    }

    /** 密钥长度取 SHA-256 摘要的前 16 字节，不要求使用者提供固定长度。 */
    private SecretKeySpec keySpec() throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] key = digest.digest(secret.getBytes(StandardCharsets.UTF_8));
        byte[] aes128 = new byte[16];
        System.arraycopy(key, 0, aes128, 0, 16);
        return new SecretKeySpec(aes128, "AES");
    }

    private boolean hasValidSecret() {
        return StringUtils.hasText(secret) && secret.getBytes(StandardCharsets.UTF_8).length >= 16;
    }
}
