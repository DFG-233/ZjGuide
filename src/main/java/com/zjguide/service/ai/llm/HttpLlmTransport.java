package com.zjguide.service.ai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 基于 JDK HttpClient 的 OpenAI 兼容协议实现。
 *
 * <p>采用 {@code /v1/chat/completions} 协议，DeepSeek、通义、Kimi 等均兼容，
 * 换供应商只需改 base_url 与 model。</p>
 */
@Component
public class HttpLlmTransport implements LlmTransport {

    private static final Logger log = LoggerFactory.getLogger(HttpLlmTransport.class);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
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
            throw new LlmException("构造请求体失败", 0, ex);
        }

        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(request.timeoutSeconds()))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + request.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        long startedAt = System.nanoTime();
        HttpResponse<String> response;
        try {
            response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        } catch (java.net.http.HttpTimeoutException ex) {
            throw new LlmException("模型调用超时：" + request.timeoutSeconds() + "s", 0, ex);
        } catch (Exception ex) {
            throw new LlmException("模型调用失败：" + ex.getClass().getSimpleName(), 0, ex);
        }
        long latencyMs = elapsedMillis(startedAt);

        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            // 不打印响应体全文，可能有敏感信息
            log.warn("模型调用返回非 2xx：status={}, model={}", status, request.model());
            throw new LlmException("模型返回 HTTP " + status, status, null);
        }

        return parseResponse(response.body(), latencyMs);
    }

    /** 解析 OpenAI 兼容响应体；不含密钥，可单独测试。 */
    LlmCallResult parseResponse(String responseBody, long latencyMs) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.asText().isBlank()) {
                throw new LlmException("模型返回内容为空");
            }
            Integer tokens = readTokens(root.get("usage"));
            return new LlmCallResult(content.asText(), tokens, latencyMs);
        } catch (LlmException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new LlmException("解析模型响应失败", 0, ex);
        }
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
