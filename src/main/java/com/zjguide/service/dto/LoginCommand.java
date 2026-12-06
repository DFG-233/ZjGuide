package com.zjguide.service.dto;

/**
 * 登录服务入参。
 *
 * @param username 用户名，允许首尾空格，服务层会 trim
 * @param password 明文密码，仅用于比对，禁止记录日志
 */
public record LoginCommand(String username, String password) {
}
