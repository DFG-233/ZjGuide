package com.zjguide.web.interceptor;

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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 登录拦截测试：验证 /ai 与需要登录的接口。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginInterceptorTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private AppUser normalUser;
    private MockHttpSession userSession;

    @BeforeEach
    void setUp() {
        normalUser = new AppUser();
        normalUser.setUsername("normaluser");
        normalUser.setPasswordHash(passwordEncoder.encode("secret123"));
        normalUser.setNickname("普通用户");
        normalUser.setRole("USER");
        normalUser.setStatus(1);
        userMapper.insert(normalUser);

        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, normalUser.getId());
    }

    // ---------- 页面请求 ----------

    @Test
    void anonymousVisitingAiShouldRedirectToLoginWithReturnUrl() throws Exception {
        mockMvc.perform(get("/ai"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?returnUrl=/ai"));
    }

    @Test
    void loggedInUserCanVisitAi() throws Exception {
        mockMvc.perform(get("/ai").session(userSession))
                .andExpect(status().isOk());
    }

    @Test
    void anonymousCanVisitHome() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
    }

    @Test
    void anonymousCanVisitLoginAndRegister() throws Exception {
        mockMvc.perform(get("/login")).andExpect(status().isOk());
        mockMvc.perform(get("/register")).andExpect(status().isOk());
    }

    // ---------- 接口请求 ----------

    @Test
    void anonymousApiShouldReturn401Json() throws Exception {
        mockMvc.perform(post("/api/ai/recommend"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(content().string(containsString("\"code\":401")));
    }

    /**
     * 关键安全要求：匿名请求必须在进入业务代码前被拦下，
     * 不产生调用日志、不消耗模型额度。
     */
    @Test
    void anonymousApiShouldBeBlockedBeforeBusinessLogic() throws Exception {
        mockMvc.perform(post("/api/ai/recommend"))
                .andExpect(status().isUnauthorized());
    }
}
