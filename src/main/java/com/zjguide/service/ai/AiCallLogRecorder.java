package com.zjguide.service.ai;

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
 * <p><strong>当前为空实现</strong>：A05 会补充 tokens、latency、错误信息等字段。
 * 先建好调用点，避免 A05 时到处补埋点。</p>
 *
 * <p>约束：匿名请求不落日志——调用方必须先确保 userId 非空。</p>
 */
@Component
public class AiCallLogRecorder {

    private static final Logger log = LoggerFactory.getLogger(AiCallLogRecorder.class);

    private final AiCallLogMapper callLogMapper;

    public AiCallLogRecorder(AiCallLogMapper callLogMapper) {
        this.callLogMapper = callLogMapper;
    }

    /**
     * 记录一次调用。
     *
     * @param userId     已登录用户 id，不得为空
     * @param requestText 原始输入
     * @param requirement 解析结果
     * @param status      SUCCESS / FALLBACK / FAILED
     */
    public void record(Long userId, String requestText, AiRequirement requirement, String status) {
        if (userId == null) {
            // 防御：匿名请求不得落库，也不应消耗额度
            log.warn("拒绝为匿名请求记录 AI 调用日志");
            return;
        }
        AiCallLog entry = new AiCallLog();
        entry.setUserId(userId);
        // request_text 列 NOT NULL：用户直接提交结构化需求时没有原始文本，
        // 用占位符代替，避免日志写入失败影响主流程
        String safeText = (requestText == null || requestText.isBlank())
                ? "[结构化需求提交]" : requestText.trim();
        entry.setRequestText(safeText.length() > 500 ? safeText.substring(0, 500) : safeText);
        entry.setStatus(status);
        entry.setCreatedAt(LocalDateTime.now());
        // TODO A05：补充 model、tokens、latencyMs、parsedJson、errorMessage
        callLogMapper.insert(entry);
    }
}
