package com.zjguide.service.ai.parser;

import com.zjguide.service.ai.dto.AiRequirement;

import java.util.Optional;

/**
 * 模型解析结果及调用元数据，供 A05 调用日志落库。
 *
 * <p>requirement 为空表示模型未产出可用结果（无配置、无密钥、调用失败或输出非法），
 * 此时由上层回退到规则解析；其余字段记录本次尝试的情况，用于排查与统计。</p>
 */
public record LlmParseOutcome(
        Optional<AiRequirement> requirement,
        String model,
        Integer tokens,
        Integer latencyMs,
        String errorMessage
) {

    public static LlmParseOutcome failed(String model, Integer tokens, Integer latencyMs, String errorMessage) {
        return new LlmParseOutcome(Optional.empty(), model, tokens, latencyMs, errorMessage);
    }

    public static LlmParseOutcome success(AiRequirement requirement, String model, Integer tokens, Integer latencyMs) {
        return new LlmParseOutcome(Optional.of(requirement), model, tokens, latencyMs, null);
    }
}
