package com.zjguide.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.domain.entity.AiCallLog;
import com.zjguide.domain.mapper.AiCallLogMapper;
import com.zjguide.service.ai.dto.AiRequirement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * AI 调用日志记录。
 *
 * <p>A05 补全 model、tokens、latencyMs、parsedJson、errorMessage 字段。
 * 日志写入失败只记录错误，不影响主流程响应。</p>
 *
 * <p>约束：匿名请求不落日志——调用方必须先确保 userId 非空。</p>
 */
@Component
public class AiCallLogRecorder {

    private static final Logger log = LoggerFactory.getLogger(AiCallLogRecorder.class);
    private static final int MAX_COLUMN_LENGTH = 500;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final AiCallLogMapper callLogMapper;

    public AiCallLogRecorder(AiCallLogMapper callLogMapper) {
        this.callLogMapper = callLogMapper;
    }

    /**
     * 记录一次调用（兼容重载，无模型元数据）。
     *
     * @param userId      已登录用户 id，不得为空
     * @param requestText 原始输入
     * @param requirement 解析结果
     * @param status      SUCCESS / FALLBACK / FAILED
     */
    public void record(Long userId, String requestText, AiRequirement requirement, String status) {
        record(userId, requestText, requirement, null, null, null, status, null);
    }

    /**
     * 记录一次调用（完整字段）。
     *
     * @param userId       已登录用户 id，不得为空
     * @param requestText  原始输入
     * @param requirement  解析结果，可空
     * @param model        本次使用的模型，未调用模型时为空
     * @param tokens       模型返回的 token 数，未返回时为空
     * @param latencyMs    模型调用耗时，未调用模型时为空
     * @param status       SUCCESS / FALLBACK / FAILED
     * @param errorMessage 降级或失败原因，成功时为空
     */
    public void record(Long userId, String requestText, AiRequirement requirement,
                       String model, Integer tokens, Integer latencyMs,
                       String status, String errorMessage) {
        if (userId == null) {
            // 防御：匿名请求不得落库，也不应消耗额度
            log.warn("拒绝为匿名请求记录 AI 调用日志");
            return;
        }
        try {
            AiCallLog entry = new AiCallLog();
            entry.setUserId(userId);
            // request_text 列 NOT NULL：用户直接提交结构化需求时没有原始文本，
            // 用占位符代替，避免日志写入失败影响主流程
            String safeText = (requestText == null || requestText.isBlank())
                    ? "[结构化需求提交]" : requestText.trim();
            entry.setRequestText(truncate(safeText));
            entry.setParsedJson(toJson(requirement));
            entry.setModel(truncateNullable(model));
            entry.setTokens(tokens);
            entry.setLatencyMs(latencyMs);
            entry.setStatus(status);
            entry.setErrorMessage(truncateNullable(errorMessage));
            entry.setCreatedAt(LocalDateTime.now());
            callLogMapper.insert(entry);
        } catch (Exception ex) {
            // 日志写入失败不能覆盖业务响应或原始异常
            log.error("写入 AI 调用日志失败：userId={}, status={}, error={}",
                    userId, status, ex.getClass().getSimpleName());
        }
    }

    private String toJson(AiRequirement requirement) {
        if (requirement == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(requirement);
        } catch (Exception ex) {
            log.warn("序列化 AI 需求失败：{}", ex.getClass().getSimpleName());
            return null;
        }
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() > MAX_COLUMN_LENGTH ? value.substring(0, MAX_COLUMN_LENGTH) : value;
    }

    private String truncateNullable(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return truncate(trimmed);
    }
}
