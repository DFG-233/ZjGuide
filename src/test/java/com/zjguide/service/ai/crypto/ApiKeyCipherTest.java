package com.zjguide.service.ai.crypto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * API Key 加解密测试。
 */
class ApiKeyCipherTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    private ApiKeyCipher cipher(String secret) {
        return new ApiKeyCipher(secret);
    }

    @Test
    void encryptThenDecryptShouldReturnOriginal() {
        ApiKeyCipher c = cipher(SECRET);
        String plain = "sk-abcdef123456";

        String stored = c.encrypt(plain);

        assertEquals(plain, c.decrypt(stored));
    }

    @Test
    void sameInputShouldProduceDifferentCipherText() {
        ApiKeyCipher c = cipher(SECRET);
        String plain = "sk-same-key";

        String first = c.encrypt(plain);
        String second = c.encrypt(plain);

        // IV 随机，两次密文必须不同；否则相同 Key 会被看出是同一个
        assertNotEquals(first, second, "两次加密结果应不同（IV 随机）");
        assertEquals(plain, c.decrypt(first));
        assertEquals(plain, c.decrypt(second));
    }

    @Test
    void wrongSecretShouldFailToDecrypt() {
        ApiKeyCipher enc = cipher(SECRET);
        ApiKeyCipher dec = cipher("ffffffffffffffffffffffffffffffff");

        String stored = enc.encrypt("sk-secret");

        assertThrows(IllegalStateException.class, () -> dec.decrypt(stored),
                "错误密钥解密应失败（GCM 认证不通过）");
    }

    @Test
    void tamperedCipherTextShouldFail() {
        ApiKeyCipher c = cipher(SECRET);
        String stored = c.encrypt("sk-secret");

        // 改动密文末尾一个字符
        char last = stored.charAt(stored.length() - 1);
        String tampered = stored.substring(0, stored.length() - 1)
                + (last == 'A' ? 'B' : 'A');

        assertThrows(IllegalStateException.class, () -> c.decrypt(tampered),
                "密文被篡改应解密失败");
    }

    @Test
    void noSecretShouldReportUnavailable() {
        assertTrue(!cipher("").isAvailable());
        assertTrue(!cipher(null).isAvailable());
    }

    @Test
    void encryptWithoutSecretShouldThrow() {
        assertThrows(IllegalStateException.class, () -> cipher("").encrypt("sk-x"));
    }

    @Test
    void nullInputShouldBeHandled() {
        ApiKeyCipher c = cipher(SECRET);
        assertEquals(null, c.encrypt(null));
        assertEquals(null, c.decrypt(null));
        assertEquals(null, c.decrypt(""));
    }

    @Test
    void storedFormatShouldHaveTwoParts() {
        ApiKeyCipher c = cipher(SECRET);
        String stored = c.encrypt("sk-format-check");

        assertTrue(stored.contains(":"), "格式应为 Base64(IV):Base64(密文)");
        assertEquals(1, stored.split(":").length - 1, "分隔符应只出现一次");
    }
}
