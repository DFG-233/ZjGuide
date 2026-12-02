package com.zjguide.common;

/**
 * 统一接口响应结构：{code, message, data}。
 *
 * @param code    业务码，0 表示成功
 * @param message 提示文案
 * @param data    业务数据
 */
public record ApiResponse<T>(int code, String message, T data) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data);
    }

    public static <T> ApiResponse<T> fail(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}
