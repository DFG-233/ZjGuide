package com.zjguide.common;

/**
 * 业务错误码。与 HTTP 状态码解耦，便于前端统一判断。
 */
public final class ErrorCode {

    /** 未登录：AI 等需要登录的接口使用，不产生调用日志。 */
    public static final int UNAUTHORIZED = 401;
    /** 无权限：普通用户访问管理接口。 */
    public static final int FORBIDDEN = 403;
    /** 请求参数不合法。 */
    public static final int BAD_REQUEST = 400;
    /** 目标资源不存在。 */
    public static final int NOT_FOUND = 404;
    /** 服务端异常。 */
    public static final int SERVER_ERROR = 500;

    private ErrorCode() {
    }
}
