package com.zjguide.service.ai.llm;

/**
 * 一次模型调用的入参。
 *
 * @param baseUrl        接口地址，如 https://api.deepseek.com
 * @param apiKey         明文密钥
 * @param model          模型名
 * @param temperature    温度
 * @param timeoutSeconds 超时秒数
 * @param systemPrompt   系统提示词
 * @param userPrompt     用户内容
 */
public record LlmRequest(String baseUrl, String apiKey, String model,
                         double temperature, int timeoutSeconds,
                         String systemPrompt, String userPrompt) {
}
