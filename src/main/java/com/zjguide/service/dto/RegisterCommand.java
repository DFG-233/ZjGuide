package com.zjguide.service.dto;

/**
 * 注册服务入参。已通过表单基础校验。
 *
 * @param username 用户名
 * @param password 明文密码，仅在 service 内部加密，不得记录日志
 * @param nickname 昵称，可为空
 */
public record RegisterCommand(String username, String password, String nickname) {
}
