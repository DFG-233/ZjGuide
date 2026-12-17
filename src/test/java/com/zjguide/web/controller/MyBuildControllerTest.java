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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * U04 我的配置页面测试：登录拦截与页面渲染。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MyBuildControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession userSession;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        user.setUsername("u04user-" + suffix);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("u04user");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());
    }

    @Test
    void anonymousVisitingMyBuildsShouldRedirectToLogin() throws Exception {
        mockMvc.perform(get("/my/builds"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?returnUrl=/my/builds"));
    }

    @Test
    void loggedInUserShouldSeeMyBuildsPage() throws Exception {
        mockMvc.perform(get("/my/builds").session(userSession))
                .andExpect(status().isOk())
                .andExpect(view().name("my/builds"));
    }

    @Test
    void unknownBuildDetailShouldReturn404Page() throws Exception {
        mockMvc.perform(get("/my/builds/999999").session(userSession))
                .andExpect(status().isNotFound());
    }
}
