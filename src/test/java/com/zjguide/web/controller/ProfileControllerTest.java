package com.zjguide.web.controller;

import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** U06 资料修改页面与提交测试。 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private AppUser user;
    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        user = new AppUser();
        user.setUsername("u06c-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("原昵称");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());
    }

    @Test
    void anonymousShouldRedirectToLogin() throws Exception {
        mockMvc.perform(get("/my/profile"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?returnUrl=/my/profile"));
        mockMvc.perform(post("/my/profile/nickname").param("nickname", "x"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void loggedInShouldSeeProfilePage() throws Exception {
        mockMvc.perform(get("/my/profile").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("my/profile"))
                .andExpect(content().string(containsString(user.getUsername())));
    }

    @Test
    void updateNicknameShouldRedirectAndPersist() throws Exception {
        mockMvc.perform(post("/my/profile/nickname").session(session).param("nickname", "新昵称"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/my/profile?updated=nickname"))
                .andExpect(flash().attributeExists("message"));

        assertEquals("新昵称", userMapper.selectById(user.getId()).getNickname());
    }

    @Test
    void blankNicknameShouldStayOnPage() throws Exception {
        mockMvc.perform(post("/my/profile/nickname").session(session).param("nickname", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name("my/profile"));
        assertEquals("原昵称", userMapper.selectById(user.getId()).getNickname());
    }

    @Test
    void changePasswordShouldRedirectAndKeepSession() throws Exception {
        mockMvc.perform(post("/my/profile/password").session(session)
                        .param("oldPassword", "secret123")
                        .param("newPassword", "newSecret456")
                        .param("confirmPassword", "newSecret456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/my/profile?updated=password"));

        assertTrue(passwordEncoder.matches("newSecret456",
                userMapper.selectById(user.getId()).getPasswordHash()));
        // 当前会话仍可访问受保护页面
        mockMvc.perform(get("/my/builds").session(session)).andExpect(status().isOk());
    }

    @Test
    void wrongOldPasswordShouldStayOnPage() throws Exception {
        mockMvc.perform(post("/my/profile/password").session(session)
                        .param("oldPassword", "wrong")
                        .param("newPassword", "newSecret456")
                        .param("confirmPassword", "newSecret456"))
                .andExpect(status().isOk())
                .andExpect(view().name("my/profile"))
                .andExpect(content().string(containsString("原密码不正确")));
    }

    @Test
    void mismatchedConfirmShouldStayOnPage() throws Exception {
        mockMvc.perform(post("/my/profile/password").session(session)
                        .param("oldPassword", "secret123")
                        .param("newPassword", "newSecret456")
                        .param("confirmPassword", "different789"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("两次输入的新密码不一致")));
    }

    @Test
    void pageShouldNotExposePassword() throws Exception {
        mockMvc.perform(get("/my/profile").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(user.getPasswordHash()))));
    }
}
