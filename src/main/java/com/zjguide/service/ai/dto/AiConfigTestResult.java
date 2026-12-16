package com.zjguide.service.ai.dto;

/**
 * 模型连通性测试结果。
 */
public record AiConfigTestResult(boolean success, long latencyMs, String model, String message) {

    public static AiConfigTestResult ok(long latencyMs, String model) {
        return new AiConfigTestResult(true, latencyMs, model, "连接成功");
    }

    public static AiConfigTestResult fail(long latencyMs, String model, String message) {
        return new AiConfigTestResult(false, latencyMs, model, message);
    }
}
