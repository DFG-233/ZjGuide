package com.zjguide.web.api;

import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AiCallLogMapper;
import com.zjguide.domain.mapper.AppUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AI 推荐接口在降级场景下的端到端测试（A03）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private AiCallLogMapper callLogMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser();
        user.setUsername("ai_api_user");
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("接口测试");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
    }

    private MockHttpSession login() throws Exception {
        MvcResult result = mockMvc.perform(post("/login")
                        .param("username", "ai_api_user")
                        .param("password", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    @Test
    void anonymousRecommendShouldReturn401AndNotWriteLog() throws Exception {
        long before = callLogMapper.selectCount(null);

        mockMvc.perform(post("/api/ai/recommend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"5000以内办公电脑\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.data").value(nullValue()));

        assertEquals(before, callLogMapper.selectCount(null),
                "未登录请求不得写入调用日志");
    }

    @Test
    void loggedInWithoutModelConfigShouldReturn200WithFallback() throws Exception {
        MockHttpSession session = login();

        mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"5000以内办公电脑，带显示器\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stage").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.fallback").value(true))
                .andExpect(jsonPath("$.data.requirement.budget").value(5000));
    }

    @Test
    void loggedInIncompleteFallbackShouldRequireMoreInfo() throws Exception {
        MockHttpSession session = login();

        mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"配个电脑\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stage").value("NEED_MORE_INFO"))
                .andExpect(jsonPath("$.data.fallback").value(true));
    }
}
