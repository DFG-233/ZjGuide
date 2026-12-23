package com.zjguide.service.ai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.net.ssl.SSLHandshakeException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 基于 OkHttp 的 OpenAI 兼容协议实现。
 *
 * <p>采用 {@code /v1/chat/completions} 协议，DeepSeek、通义、Kimi 等均兼容，
 * 换供应商只需改 base_url 与 model。</p>
 *
 * <p><strong>为什么用 OkHttp 而不是 JDK HttpClient（D1）</strong>：
 * 域名常解析出多个 A 记录，其中个别 CDN 地址可能不可达。JDK HttpClient 只会使用
 * 解析出的第一个地址，遇到连接超时后直接失败、不会换地址重试，表现为「AI 完全不可用」。
 * OkHttp 的 RouteSelector 会把解析出的地址逐个尝试，前一个连接失败即回退到下一个。</p>
 */
@Component
public class HttpLlmTransport implements LlmTransport {

    private static final Logger log = LoggerFactory.getLogger(HttpLlmTransport.class);

    /** 连接阶段超时：单个地址等这么久仍连不上就换下一个（D1）。 */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    /** 建连后的读超时下限，实际取调用方传入的 timeoutSeconds 与它的较大值。 */
    private static final Duration MIN_READ_TIMEOUT = Duration.ofSeconds(5);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT)
            .readTimeout(MIN_READ_TIMEOUT)
            .build();

    @Override
    public LlmCallResult chat(LlmRequest request) throws LlmException {
        String endpoint = normalize(request.baseUrl()) + "/v1/chat/completions";

        Map<String, Object> payload = Map.of(
                "model", request.model(),
                "temperature", request.temperature(),
                "messages", List.of(
                        Map.of("role", "system", "content", request.systemPrompt()),
                        Map.of("role", "user", "content", request.userPrompt())
                )
        );

        String body;
        try {
            body = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new LlmException("构造请求体失败", 0, LlmException.FailureKind.UNKNOWN, ex);
        }

        // 单次调用的总超时由调用方配置决定；读写超时也按配置放宽，避免长输出被截断
        int timeoutSeconds = Math.max(1, request.timeoutSeconds());
        Duration readTimeout = Duration.ofSeconds(timeoutSeconds);
        OkHttpClient callClient = readTimeout.compareTo(MIN_READ_TIMEOUT) > 0
                ? client.newBuilder()
                    .readTimeout(readTimeout)
                    .callTimeout(Duration.ofSeconds(timeoutSeconds))
                    .build()
                : client;

        Request httpRequest = new Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + request.apiKey())
                .post(RequestBody.create(body, JSON))
                .build();

        long startedAt = System.nanoTime();
        int status;
        String responseBody;
        try (Response response = callClient.newCall(httpRequest).execute()) {
            status = response.code();
            ResponseBody responseBodyObj = response.body();
            responseBody = responseBodyObj == null ? "" : responseBodyObj.string();
        } catch (SocketTimeoutException ex) {
            throw new LlmException("模型调用超时：" + timeoutSeconds + "s",
                    0, LlmException.FailureKind.TIMEOUT, ex);
        } catch (SSLHandshakeException ex) {
            throw new LlmException("模型调用失败：TLS 握手失败",
                    0, LlmException.FailureKind.TLS, ex);
        } catch (UnknownHostException ex) {
            throw new LlmException("模型调用失败：DNS 解析失败，域名无法解析",
                    0, LlmException.FailureKind.DNS, ex);
        } catch (ConnectException | NoRouteToHostException ex) {
            throw new LlmException("模型调用失败：无法连接服务器（连接被拒绝或网络不可达）",
                    0, LlmException.FailureKind.CONNECT, ex);
        } catch (IOException ex) {
            // OkHttp 把「所有地址都连不上」收敛成 IOException，这里仍归类为连接问题
            throw new LlmException("模型调用失败：" + describeIoFailure(ex),
                    0, LlmException.FailureKind.CONNECT, ex);
        }
        long latencyMs = elapsedMillis(startedAt);

        if (status < 200 || status >= 300) {
            // 不打印响应体全文，可能有敏感信息
            log.warn("模型调用返回非 2xx：status={}, model={}", status, request.model());
            throw new LlmException("模型返回 HTTP " + status, status, LlmException.FailureKind.HTTP, null);
        }

        return parseResponse(responseBody, latencyMs);
    }

    /** 解析 OpenAI 兼容响应体；不含密钥，可单独测试。 */
    LlmCallResult parseResponse(String responseBody, long latencyMs) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.asText().isBlank()) {
                throw new LlmException("模型返回内容为空", 0, LlmException.FailureKind.PARSE, null);
            }
            Integer tokens = readTokens(root.get("usage"));
            return new LlmCallResult(content.asText(), tokens, latencyMs);
        } catch (LlmException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new LlmException("解析模型响应失败", 0, LlmException.FailureKind.PARSE, ex);
        }
    }

    /**
     * 把 OkHttp 的 IOException 细化成可读原因（D5）。
     *
     * <p>OkHttp 在所有地址都连接失败时抛出 {@link ConnectException}，消息形如
     * 「Failed to connect to host/ip:port」；这里保留关键信息但不输出请求头。</p>
     */
    String describeIoFailure(IOException ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return "网络连接失败";
        }
        String trimmed = message.trim();
        return trimmed.length() > 200 ? trimmed.substring(0, 200) : trimmed;
    }

    /** usage.total_tokens 缺失或非法时返回 null，不猜测、不填 0。 */
    private Integer readTokens(JsonNode usage) {
        if (usage == null || usage.isNull()) {
            return null;
        }
        JsonNode total = usage.get("total_tokens");
        if (total == null || !total.isNumber()) {
            return null;
        }
        long value = total.asLong();
        if (value < 0 || value > Integer.MAX_VALUE) {
            return null;
        }
        return (int) value;
    }

    private long elapsedMillis(long startedAt) {
        long elapsedNanos = System.nanoTime() - startedAt;
        if (elapsedNanos <= 0) {
            return 0L;
        }
        return elapsedNanos / 1_000_000L;
    }

    /** 去掉尾部斜杠，避免拼出双斜杠。 */
    private String normalize(String baseUrl) {
        if (baseUrl == null) {
            return "";
        }
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
