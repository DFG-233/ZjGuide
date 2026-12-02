package com.zjguide.common;

/**
 * 可预期的业务异常，由统一异常处理转换为 ApiResponse。
 */
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
