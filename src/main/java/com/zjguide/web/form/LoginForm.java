package com.zjguide.web.form;

import jakarta.validation.constraints.NotBlank;

/**
 * 登录表单。
 *
 * <p>只校验非空；长度和格式不在此限制，避免通过表单校验差异泄露账号规则。</p>
 */
public class LoginForm {

    @NotBlank(message = "请输入用户名")
    private String username;

    @NotBlank(message = "请输入密码")
    private String password;

    /** 登录后回跳地址，只允许站内相对路径。 */
    private String returnUrl;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public void setReturnUrl(String returnUrl) {
        this.returnUrl = returnUrl;
    }
}
