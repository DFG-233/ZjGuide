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
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URI;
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
 *
 * <p><strong>连接超时与总预算（A-1）</strong>：单个地址的连接超时不能等于整次调用的总预算，
 * 否则第一个地址（如黑洞 IP）会把预算吃光，后面的地址没有机会尝试。这里把单地址连接超时
 * 收紧到 {@value #CONNECT_TIMEOUT_SECONDS} 秒，并按「解析出的地址数 × 单地址超时 + 余量」
 * 计算总预算（至少不低于调用方传入的 timeoutSeconds），保证多地址回退有足够时间窗口。</p>
 */
@Component
public class HttpLlmTransport implements LlmTransport {

    private static final Logger log = LoggerFactory.getLogger(HttpLlmTransport.class);

    /** 单地址连接超时（A-1）：等这么久仍连不上就换下一个地址。 */
    static final int CONNECT_TIMEOUT_SECONDS = 2;

    /** 读超时下限，实际取调用方传入的 timeoutSeconds 与它的较大值。 */
    private static final Duration MIN_READ_TIMEOUT = Duration.ofSeconds(5);

    /** 总预算余量：留给成功地址完成 TLS 握手与等待模型响应。 */
    static final int BUDGET_MARGIN_SECONDS = 3;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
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

        // 单次调用的总预算：至少覆盖「逐个地址连接 + 成功地址响应」，但不低于调用方配置的 timeoutSeconds
        int timeoutSeconds = Math.max(1, request.timeoutSeconds());
        int addressCount = resolveAddressCount(request.baseUrl());
        int budgetSeconds = budgetSeconds(timeoutSeconds, addressCount);
        Duration readTimeout = Duration.ofSeconds(Math.max(timeoutSeconds, MIN_READ_TIMEOUT.toSeconds()));
        OkHttpClient callClient = client.newBuilder()
                .readTimeout(readTimeout)
                .callTimeout(Duration.ofSeconds(budgetSeconds))
                .build();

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
            if (isConnectTimeout(ex)) {
                // 单个地址连接超时：OkHttp 已逐个尝试全部地址，仍没有一个能在单地址超时内连上
                throw new LlmException("模型调用失败：连接超时（" + addressCount
                        + " 个地址均未能在 " + CONNECT_TIMEOUT_SECONDS + " 秒内建立连接）",
                        0, LlmException.FailureKind.CONNECT, ex);
            }
            throw new LlmException("模型调用超时：" + timeoutSeconds + "s（等待响应超时）",
                    0, LlmException.FailureKind.TIMEOUT, ex);
        } catch (InterruptedIOException ex) {
            // callTimeout 触发：整次调用（含多地址重试）耗尽了总预算
            throw new LlmException("模型调用超时：" + budgetSeconds + "s（已尝试全部地址仍未完成）",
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

    /**
     * 计算整次调用的总预算（秒）。
     *
     * <p>取「调用方配置的 timeoutSeconds」与「地址数 × 单地址连接超时 + 余量」的较大值：
     * 前者保证正常调用不被无故缩短，后者保证多地址回退不会被总预算提前掐断。</p>
     */
    static int budgetSeconds(int timeoutSeconds, int addressCount) {
        int attempts = Math.max(1, addressCount);
        int retryBudget = attempts * CONNECT_TIMEOUT_SECONDS + BUDGET_MARGIN_SECONDS;
        return Math.max(timeoutSeconds, retryBudget);
    }

    /** 尽力解析主机名对应的地址数量；解析失败按 1 个处理（后续仍会走 OkHttp 的 DNS 异常路径）。 */
    int resolveAddressCount(String baseUrl) {
        try {
            URI uri = URI.create(normalize(baseUrl));
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return 1;
            }
            InetAddress[] addresses = InetAddress.getAllByName(host);
            return Math.max(1, addresses.length);
        } catch (Exception ex) {
            return 1;
        }
    }

    /**
     * OkHttp 连接超时抛出的是 SocketTimeoutException，消息为 "Connect timed out"；
     * 读超时的消息为 "timeout"。据此区分「连不上任何地址」与「连上了但等响应超时」。
     */
    boolean isConnectTimeout(SocketTimeoutException ex) {
        String message = ex.getMessage();
        return message != null && message.toLowerCase().contains("connect");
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
