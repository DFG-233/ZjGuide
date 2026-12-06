package com.zjguide.common;

/**
 * Session 键常量。
 *
 * <p>登录态统一从 {@link #LOGIN_USER_ID} 读取，禁止在业务代码中重复书写字符串字面量，
 * 避免键名拼写不一致导致"已登录却读不到用户"。</p>
 */
public final class SessionKeys {

    /** 已登录用户 id。值为 Long，仅当用户登录成功后写入。 */
    public static final String LOGIN_USER_ID = "LOGIN_USER_ID";

    private SessionKeys() {
    }
}
