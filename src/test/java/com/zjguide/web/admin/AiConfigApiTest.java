package com.zjguide.web.admin;

import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AiConfig;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AiConfigMapper;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * AI 配置后台接口与页面测试（A06）：权限、增删改与响应脱敏。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiConfigApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private AiConfigMapper configMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession userSession;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        AppUser normal = new AppUser();
        normal.setUsername("cfguser");
        normal.setPasswordHash(passwordEncoder.encode("secret123"));
        normal.setNickname("cfguser");
        normal.setRole("USER");
        normal.setStatus(1);
        userMapper.insert(normal);
        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, normal.getId());

        AppUser admin = new AppUser();
        admin.setUsername("cfgadmin");
        admin.setPasswordHash(passwordEncoder.encode("secret123"));
        admin.setNickname("cfgadmin");
        admin.setRole("ADMIN");
        admin.setStatus(1);
        userMapper.insert(admin);
        adminSession = new MockHttpSession();
        adminSession.setAttribute(SessionKeys.LOGIN_USER_ID, admin.getId());
    }

    private void insertConfig(String model, int isDefault) {
        AiConfig config = new AiConfig();
        config.setProviderName("p");
        config.setBaseUrl("https://api.example.com");
        config.setModel(model);
        config.setTemperature(new BigDecimal("0.30"));
        config.setTimeoutSeconds(20);
        config.setIsDefault(isDefault);
        configMapper.insert(config);
    }

    @Test
    void anonymousApiShouldReturn401AndPageRedirect() throws Exception {
        mockMvc.perform(get("/admin/api/ai-configs"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/ai-config"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void normalUserShouldBeForbidden() throws Exception {
        mockMvc.perform(get("/admin/api/ai-configs").session(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/ai-config").session(userSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminPageShouldRenderTemplate() throws Exception {
        mockMvc.perform(get("/admin/ai-config").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/ai-config"))
                // D2：页面需常驻加密密钥告警区块（未配置时由脚本显示）
                .andExpect(content().string(containsString("secretWarning")));
    }

    /** D2：状态接口返回加密主密钥是否已配置，且受管理员权限保护。 */
    @Test
    void statusEndpointShouldExposeKeySecretFlagOnlyToAdmin() throws Exception {
        mockMvc.perform(get("/admin/api/ai-configs/status"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/api/ai-configs/status").session(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/api/ai-configs/status").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.keySecretConfigured").isBoolean());
    }

    /** D4：调用日志页面受管理员权限保护，普通用户与游客不可访问。 */
    @Test
    void aiLogsPageShouldRequireAdmin() throws Exception {
        mockMvc.perform(get("/admin/ai-logs"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/admin/ai-logs").session(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/ai-logs").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/ai-logs"))
                .andExpect(content().string(containsString("AI 调用日志")));
    }

    @Test
    void adminRootShouldRedirectToAiConfig() throws Exception {
        mockMvc.perform(get("/admin").session(adminSession))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void listShouldNotExposeSecrets() throws Exception {
        insertConfig("m1", 1);

        mockMvc.perform(get("/admin/api/ai-configs").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].model").value("m1"))
                .andExpect(jsonPath("$.data[0].apiKeyCipher").doesNotExist())
                .andExpect(content().string(not(containsString("apiKeyCipher"))));
    }

    @Test
    void invalidCreateRequestShouldReturn400() throws Exception {
        String body = "{\"providerName\":\"p\",\"baseUrl\":\"ftp://bad\","
                + "\"model\":\"m\",\"apiKey\":\"sk-1234567890\"}";
        mockMvc.perform(post("/admin/api/ai-configs")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void setDefaultShouldMoveDefaultFlag() throws Exception {
        insertConfig("m1", 1);
        insertConfig("m2", 0);
        Long secondId = configMapper.selectList(null).stream()
                .filter(c -> "m2".equals(c.getModel())).findFirst().orElseThrow().getId();

        mockMvc.perform(put("/admin/api/ai-configs/" + secondId + "/default").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isDefault").value(1));

        mockMvc.perform(get("/admin/api/ai-configs").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.isDefault==1)]", org.hamcrest.Matchers.hasSize(1)));
    }

    @Test
    void deleteShouldReturnOk() throws Exception {
        insertConfig("m1", 0);
        Long id = configMapper.selectList(null).get(0).getId();

        mockMvc.perform(delete("/admin/api/ai-configs/" + id).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }
}
