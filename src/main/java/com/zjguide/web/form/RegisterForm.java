package com.zjguide.web.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 注册表单。
 *
 * <p>校验只覆盖基本格式；"两次密码一致"与"用户名是否被占用"需要业务逻辑，
 * 放在控制器和 service 中处理。</p>
 */
public class RegisterForm {

    private static final String USERNAME_PATTERN = "^[A-Za-z_][A-Za-z0-9_]{2,19}$";

    @NotBlank(message = "请输入用户名")
    @Pattern(regexp = USERNAME_PATTERN,
            message = "用户名需 3–20 位，以字母或下划线开头，只含字母、数字和下划线")
    private String username;

    @NotBlank(message = "请输入密码")
    @Size(min = 6, max = 64, message = "密码需 6–64 位")
    private String password;

    @NotBlank(message = "请再次输入密码")
    private String confirmPassword;

    @Size(max = 50, message = "昵称最多 50 个字符")
    private String nickname;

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

    public String getConfirmPassword() {
        return confirmPassword;
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = confirmPassword;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }
}
