package com.zjguide.service.ai.parser;

import com.zjguide.service.ai.dto.AiRequirement;

import java.util.Optional;

/**
 * 自然语言转结构化需求。
 *
 * <p>约定：<strong>解析失败返回 empty，不要抛异常</strong>。
 * 上层据此决定回退到另一个实现，而不是把错误抛给用户。</p>
 */
public interface RequirementParser {

    /**
     * 解析需求描述。
     *
     * @param text 用户输入，非空
     * @return 解析结果；无法解析时返回 empty
     */
    Optional<AiRequirement> parse(String text);

    /** 解析器名称，用于日志与排查。 */
    String name();
}
