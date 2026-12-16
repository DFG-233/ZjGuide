package com.zjguide.service.ai.llm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * HttpLlmTransport 响应解析测试（A05）：不发起网络请求。
 */
class HttpLlmTransportTest {

    private final HttpLlmTransport transport = new HttpLlmTransport();

    @Test
    void shouldParseContentTokensAndLatency() {
        String body = "{\"choices\":[{\"message\":{\"content\":\"ok\"}}],"
                + "\"usage\":{\"total_tokens\":321}}";

        LlmCallResult result = transport.parseResponse(body, 456L);

        assertEquals("ok", result.content());
        assertEquals(321, result.tokens());
        assertEquals(456L, result.latencyMs());
    }

    @Test
    void missingUsageShouldLeaveTokensNull() {
        String body = "{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}";

        LlmCallResult result = transport.parseResponse(body, 10L);

        assertEquals("ok", result.content());
        assertNull(result.tokens(), "供应商未返回 usage 时不得填 0 冒充");
    }

    @Test
    void nonNumericUsageShouldLeaveTokensNull() {
        String body = "{\"choices\":[{\"message\":{\"content\":\"ok\"}}],"
                + "\"usage\":{\"total_tokens\":\"abc\"}}";

        assertNull(transport.parseResponse(body, 0L).tokens());
    }

    @Test
    void emptyContentShouldThrowLlmException() {
        String body = "{\"choices\":[{\"message\":{\"content\":\"\"}}]}";

        assertThrows(LlmException.class, () -> transport.parseResponse(body, 0L));
    }

    @Test
    void invalidBodyShouldThrowLlmException() {
        assertThrows(LlmException.class, () -> transport.parseResponse("not json", 0L));
    }
}
