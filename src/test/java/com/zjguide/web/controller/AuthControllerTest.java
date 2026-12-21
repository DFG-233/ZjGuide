package com.zjguide.web.controller;

import com.zjguide.domain.mapper.AppUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * 注册接口集成测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Test
    void registerPageShouldRender() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(content().string(containsString("注册 ZjGuide")));
    }

    @Test
    void validSubmitShouldRedirectToLogin() throws Exception {
        // V8 迁移会预置一个 admin 管理员账号，这里只断言注册前后用户数量 +1
        Long before = userMapper.selectCount(null);

        mockMvc.perform(post("/register")
                        .param("username", "newuser")
                        .param("password", "secret123")
                        .param("confirmPassword", "secret123")
                        .param("nickname", "新用户"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        Long after = userMapper.selectCount(null);
        org.junit.jupiter.api.Assertions.assertEquals(before + 1L, after);
    }

    @Test
    void shortUsernameShouldStayOnPage() throws Exception {
        mockMvc.perform(post("/register")
                        .param("username", "ab")
                        .param("password", "secret123")
                        .param("confirmPassword", "secret123"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("form", "username"));
    }

    @Test
    void passwordMismatchShouldStayOnPage() throws Exception {
        mockMvc.perform(post("/register")
                        .param("username", "mismatch")
                        .param("password", "secret123")
                        .param("confirmPassword", "different123"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("form", "confirmPassword"));
    }

    @Test
    void duplicateUsernameShouldShowGlobalError() throws Exception {
        mockMvc.perform(post("/register")
                        .param("username", "dupuser")
                        .param("password", "secret123")
                        .param("confirmPassword", "secret123"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/register")
                        .param("username", "dupuser")
                        .param("password", "other123")
                        .param("confirmPassword", "other123"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attribute("globalError", containsString("已被占用")));
    }

    @Test
    void responseShouldNotContainPlainPassword() throws Exception {
        mockMvc.perform(post("/register")
                        .param("username", "leakcheck")
                        .param("password", "secret123")
                        .param("confirmPassword", "secret123"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/register"))
                .andExpect(content().string(not(containsString("secret123"))));
    }
}
