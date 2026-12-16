package com.zjguide.service.ai.parser;

import com.zjguide.service.ai.dto.AiRequirement;

/**
 * 需求解析结果，显式记录本次解析是否走了降级路径。
 *
 * <p>{@code fallback=true} 表示模型不可用或解析失败，实际使用了规则解析。
 * 响应层的 fallback 标记直接取自此字段，不从置信度反推。</p>
 */
public record ParseResult(AiRequirement requirement, boolean fallback) {
}
