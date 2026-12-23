package com.zjguide.service.ai.llm;

/**
 * 模型调用异常。
 *
 * <p>上层捕获后回退到规则解析，因此异常信息只需供日志排查，
 * <strong>绝不能包含 API Key</strong>。</p>
 */
public class LlmException extends RuntimeException {

    /**
     * 失败原因分类：把底层异常收敛成可读、可统计的几类，便于排查（D5）。
     */
    public enum FailureKind {
        /** DNS 解析失败，域名无法解析出地址 */
        DNS,
        /** 连接被拒绝、网络不可达、连接超时 */
        CONNECT,
        /** TLS 握手失败、证书校验失败 */
        TLS,
        /** 整体调用超时 */
        TIMEOUT,
        /** 服务端返回非 2xx */
        HTTP,
        /** 响应体无法解析或内容为空 */
        PARSE,
        /** 其他未归类错误 */
        UNKNOWN
    }

    private final int statusCode;
    private final FailureKind failureKind;

    public LlmException(String message, int statusCode, Throwable cause) {
        this(message, statusCode, FailureKind.UNKNOWN, cause);
    }

    public LlmException(String message, int statusCode, FailureKind failureKind, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.failureKind = failureKind == null ? FailureKind.UNKNOWN : failureKind;
    }

    public LlmException(String message) {
        this(message, 0, FailureKind.UNKNOWN, null);
    }

    /** HTTP 状态码，0 表示非 HTTP 层错误（如超时）。 */
    public int getStatusCode() {
        return statusCode;
    }

    /** 失败原因分类，供日志与页面区分「DNS 失败」「TLS 失败」等。 */
    public FailureKind getFailureKind() {
        return failureKind;
    }
}
