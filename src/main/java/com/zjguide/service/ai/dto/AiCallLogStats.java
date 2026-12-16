package com.zjguide.service.ai.dto;

/**
 * AI 调用汇总统计，供后台日志页与 X01 仪表盘消费。
 */
public class AiCallLogStats {

    private Long total;
    private Long successCount;
    private Long fallbackCount;
    private Long failedCount;
    private Double successRate;
    private Double avgLatencyMs;
    private Long totalTokens;
    private Long modelCallCount;

    public Long getTotal() { return total; }
    public void setTotal(Long total) { this.total = total; }
    public Long getSuccessCount() { return successCount; }
    public void setSuccessCount(Long successCount) { this.successCount = successCount; }
    public Long getFallbackCount() { return fallbackCount; }
    public void setFallbackCount(Long fallbackCount) { this.fallbackCount = fallbackCount; }
    public Long getFailedCount() { return failedCount; }
    public void setFailedCount(Long failedCount) { this.failedCount = failedCount; }
    public Double getSuccessRate() { return successRate; }
    public void setSuccessRate(Double successRate) { this.successRate = successRate; }
    public Double getAvgLatencyMs() { return avgLatencyMs; }
    public void setAvgLatencyMs(Double avgLatencyMs) { this.avgLatencyMs = avgLatencyMs; }
    public Long getTotalTokens() { return totalTokens; }
    public void setTotalTokens(Long totalTokens) { this.totalTokens = totalTokens; }
    public Long getModelCallCount() { return modelCallCount; }
    public void setModelCallCount(Long modelCallCount) { this.modelCallCount = modelCallCount; }
}
