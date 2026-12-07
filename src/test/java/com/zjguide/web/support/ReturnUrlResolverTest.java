package com.zjguide.web.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 回跳地址安全校验测试。
 *
 * <p>重点防御开放重定向：攻击者引导用户访问 /login?returnUrl=https://evil.com，
 * 登录成功后把用户送去钓鱼站。</p>
 */
class ReturnUrlResolverTest {

    @Test
    void normalPathShouldPass() {
        assertEquals("/build", ReturnUrlResolver.resolve("/build"));
        assertEquals("/ai", ReturnUrlResolver.resolve("/ai"));
        assertEquals("/", ReturnUrlResolver.resolve("/"));
        assertEquals("/build?slot=CPU", ReturnUrlResolver.resolve("/build?slot=CPU"));
    }

    @Test
    void nullOrBlankShouldFallback() {
        assertEquals("/", ReturnUrlResolver.resolve(null));
        assertEquals("/", ReturnUrlResolver.resolve(""));
        assertEquals("/", ReturnUrlResolver.resolve("   "));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://evil.com",
            "http://evil.com",
            "//evil.com",
            "///evil.com",
            "javascript:alert(1)",
            "/\\evil.com",
            "\\evil.com",
            "evil.com",
            "../etc/passwd"
    })
    void dangerousInputShouldFallbackToRoot(String dangerous) {
        assertEquals("/", ReturnUrlResolver.resolve(dangerous),
                "危险地址必须被拒绝：" + dangerous);
    }

    @Test
    void leadingWhitespaceShouldBeTrimmed() {
        assertEquals("/build", ReturnUrlResolver.resolve("  /build  "));
    }
}
