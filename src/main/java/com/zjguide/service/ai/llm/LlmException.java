package com.zjguide.service.ai.llm;

/**
 * 模型调用异常。
 *
 * <p>上层捕获后回退到规则解析，因此异常信息只需供日志排查，
 * <strong>绝不能包含 API Key</strong>。</p>
 */
public class LlmException extends RuntimeException {

    private final int statusCode;

    public LlmException(String message, int statusCode, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public LlmException(String message) {
        this(message, 0, null);
    }

    /** HTTP 状态码，0 表示非 HTTP 层错误（如超时）。 */
    public int getStatusCode() {
        return statusCode;
    }
}
