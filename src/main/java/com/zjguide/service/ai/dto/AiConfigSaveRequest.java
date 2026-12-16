package com.zjguide.service.ai.dto;

import java.math.BigDecimal;

/**
 * AI 供应商配置新增/编辑入参。编辑时 apiKey 留空表示不修改原密钥。
 */
public class AiConfigSaveRequest {

    private String providerName;
    private String baseUrl;
    private String model;
    /** 明文 API Key；只在请求体中出现，服务端不记录日志。 */
    private String apiKey;
    /** 显式清空已保存密钥；与 apiKey 互斥。 */
    private Boolean clearKey;
    private BigDecimal temperature;
    private Integer timeoutSeconds;

    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public Boolean getClearKey() { return clearKey; }
    public void setClearKey(Boolean clearKey) { this.clearKey = clearKey; }
    public BigDecimal getTemperature() { return temperature; }
    public void setTemperature(BigDecimal temperature) { this.temperature = temperature; }
    public Integer getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(Integer timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
}
