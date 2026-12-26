package com.zjguide.service.ai.llm;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    /** D5：解析失败归类为 PARSE，便于排查「模型返回非法内容」。 */
    @Test
    void parseFailureShouldBeCategorizedAsParse() {
        LlmException ex = assertThrows(LlmException.class,
                () -> transport.parseResponse("not json", 0L));
        assertEquals(LlmException.FailureKind.PARSE, ex.getFailureKind());
    }

    /** D5：连接类 IOException 应给出可读描述，便于区分「连不上」与其他错误。 */
    @Test
    void connectFailureDescriptionShouldBeReadable() {
        String described = transport.describeIoFailure(
                new ConnectException("Failed to connect to api.example.com/10.0.0.1:443"));
        assertTrue(described.contains("Failed to connect"), described);
    }

    /** D5：异常消息为空时给出兜底文案，不返回 null。 */
    @Test
    void emptyFailureDescriptionShouldFallBackToDefault() {
        assertEquals("网络连接失败", transport.describeIoFailure(new IOException()));
    }

    // ---------- A-1：连接超时与总预算 ----------

    /** A-1：多地址时总预算必须覆盖「逐个地址连接 + 余量」，不能被调用方的小超时掐断。 */
    @Test
    void budgetShouldCoverMultipleAddressAttempts() {
        // 2 个地址 × 2s 单地址超时 + 3s 余量 = 7s
        assertEquals(7, HttpLlmTransport.budgetSeconds(5, 2));
        assertEquals(9, HttpLlmTransport.budgetSeconds(5, 3));
    }

    /** A-1：单地址且调用方配置更大时，以调用方配置为准，不缩短正常调用。 */
    @Test
    void budgetShouldRespectCallerTimeoutWhenLarger() {
        assertEquals(20, HttpLlmTransport.budgetSeconds(20, 1));
        assertEquals(20, HttpLlmTransport.budgetSeconds(20, 2));
    }

    /** A-1：地址数为 0 或负数时按 1 个处理，不出现负预算。 */
    @Test
    void budgetShouldTreatNonPositiveAddressCountAsOne() {
        assertEquals(5, HttpLlmTransport.budgetSeconds(1, 0));
        assertEquals(5, HttpLlmTransport.budgetSeconds(1, -3));
    }

    /** A-1：连接超时与读超时必须能被区分，避免「连不上」被误报成「调用超时」。 */
    @Test
    void connectTimeoutShouldBeDistinguishedFromReadTimeout() {
        assertTrue(transport.isConnectTimeout(new SocketTimeoutException("Connect timed out")));
        assertTrue(transport.isConnectTimeout(new SocketTimeoutException("connect timed out")));
        assertEquals(false, transport.isConnectTimeout(new SocketTimeoutException("timeout")));
        assertEquals(false, transport.isConnectTimeout(new SocketTimeoutException()));
    }
}
