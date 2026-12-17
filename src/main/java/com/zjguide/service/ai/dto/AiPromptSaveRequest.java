package com.zjguide.service.ai.dto;

/**
 * 新增提示词版本入参（A07）。版本号由服务端生成，不接受客户端指定。
 */
public class AiPromptSaveRequest {

    /** PARSE / EXPLAIN。 */
    private String code;
    private String content;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}
