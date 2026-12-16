package com.zjguide.service.ai.llm;

/**
 * 模型调用结果：响应内容 + 可观测字段。
 *
 * @param content   模型返回的文本内容
 * @param tokens    供应商返回的 usage.total_tokens；未返回时为 null
 * @param latencyMs 本次 HTTP 调用耗时（毫秒）
 */
public record LlmCallResult(String content, Integer tokens, long latencyMs) {
}
