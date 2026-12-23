package com.zjguide.service.ai.dto;

/**
 * AI 配置前置状态（D2）。
 *
 * @param keySecretConfigured 加密主密钥 AI_KEY_SECRET 是否已配置；未配置时无法保存 API Key
 */
public record AiConfigStatus(boolean keySecretConfigured) {
}
