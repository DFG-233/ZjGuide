package com.zjguide.service.dto;

/**
 * 当前登录用户的精简信息。
 *
 * <p>只包含页面展示与权限判断所需字段，<strong>不包含密码哈希</strong>，
 * 避免经由 Session 或模板意外泄露。</p>
 *
 * @param id       用户 id
 * @param username 用户名
 * @param nickname 昵称，未设置时等于用户名
 * @param role     角色，USER 或 ADMIN
 */
public record LoginUser(Long id, String username, String nickname, String role) {

    /** 管理员角色常量。 */
    public static final String ROLE_ADMIN = "ADMIN";

    /** 是否为管理员。 */
    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }
}
