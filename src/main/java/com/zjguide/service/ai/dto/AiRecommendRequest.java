package com.zjguide.service.ai.dto;

import jakarta.validation.constraints.Size;

/**
 * 推荐请求。
 *
 * <p>两种用法：</p>
 * <ul>
 *   <li>只传 text：由解析层理解自然语言</li>
 *   <li>传 requirement：用户在回显页修改后的结构化需求，直接生成</li>
 * </ul>
 *
 * <p>两者至少传一个，由服务层校验。</p>
 */
public class AiRecommendRequest {

    /** 自然语言输入，最多 500 字。 */
    @Size(max = 500, message = "需求描述最多 500 字")
    private String text;

    /** 用户在需求回显页确认或修改后的结构化需求。 */
    private AiRequirement requirement;

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public AiRequirement getRequirement() { return requirement; }
    public void setRequirement(AiRequirement requirement) { this.requirement = requirement; }
}
