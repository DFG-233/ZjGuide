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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * 登录与退出接口的集成测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private AppUser user;

    @BeforeEach
    void setUp() {
        user = new AppUser();
        user.setUsername("loginuser");
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("登录用户");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
    }

    @Test
    void loginPageShouldRender() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attributeExists("form"));
    }

    @Test
    void correctCredentialsShouldLoginAndRedirect() throws Exception {
        MvcResult result = mockMvc.perform(post("/login")
                        .param("username", "loginuser")
                        .param("password", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session, "登录成功应创建 Session");
        assertEquals(user.getId(), session.getAttribute(SessionKeys.LOGIN_USER_ID));
    }

    @Test
    void wrongPasswordShouldStayOnPage() throws Exception {
        mockMvc.perform(post("/login")
                        .param("username", "loginuser")
                        .param("password", "wrong"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attribute("globalError", "用户名或密码错误"));
    }

    @Test
    void unknownUserShouldShowSameMessage() throws Exception {
        mockMvc.perform(post("/login")
                        .param("username", "ghost")
                        .param("password", "secret123"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("globalError", "用户名或密码错误"));
    }

    @Test
    void blankFieldsShouldShowFieldErrors() throws Exception {
        mockMvc.perform(post("/login").param("username", "").param("password", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attributeHasFieldErrors("form", "username", "password"));
    }

    @Test
    void returnUrlShouldBeHonoredWhenSafe() throws Exception {
        mockMvc.perform(post("/login")
                        .param("username", "loginuser")
                        .param("password", "secret123")
                        .param("returnUrl", "/build"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/build"));
    }

    /** 开放重定向防护：站外地址必须被忽略。 */
    @Test
    void externalReturnUrlShouldBeIgnored() throws Exception {
        mockMvc.perform(post("/login")
                        .param("username", "loginuser")
                        .param("password", "secret123")
                        .param("returnUrl", "https://evil.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void protocolRelativeReturnUrlShouldBeIgnored() throws Exception {
        mockMvc.perform(post("/login")
                        .param("username", "loginuser")
                        .param("password", "secret123")
                        .param("returnUrl", "//evil.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void loggedInUserVisitingLoginPageShouldRedirectHome() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());

        mockMvc.perform(get("/login").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void logoutShouldInvalidateSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());

        mockMvc.perform(post("/logout").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attributeExists("message"));

        // MockHttpSession 在 invalidate 后对象仍存在，用 isInvalid 判断是否已失效，
        // 并确认登录态属性已不可读（真实容器中 Session 会被销毁）。
        assertTrue(session.isInvalid(), "退出后 Session 应已失效");
        assertThrows(IllegalStateException.class,
                () -> session.getAttribute(SessionKeys.LOGIN_USER_ID),
                "失效后读取属性应抛出 IllegalStateException");
    }

    @Test
    void disabledUserCannotLogin() throws Exception {
        user.setStatus(0);
        userMapper.updateById(user);

        mockMvc.perform(post("/login")
                        .param("username", "loginuser")
                        .param("password", "secret123"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("globalError", "用户名或密码错误"));
    }

    @Test
    void loginPageShouldNotExposePasswordInResponse() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(content -> {
                    String body = content.getResponse().getContentAsString();
                    if (body.contains("secret123")) {
                        throw new AssertionError("响应中不应出现密码");
                    }
                });
    }
}
