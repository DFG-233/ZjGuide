package com.zjguide.web.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 修改昵称表单（U06）。 */
public class ProfileForm {

    @NotBlank(message = "请输入昵称")
    @Size(max = 50, message = "昵称最多 50 个字符")
    private String nickname;

    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
}
