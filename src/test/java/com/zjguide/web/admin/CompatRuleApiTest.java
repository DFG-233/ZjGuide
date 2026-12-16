package com.zjguide.web.admin;

import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 规则管理接口集成测试：管理员权限、CRUD 回读与试算。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompatRuleApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession userSession;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        AppUser normal = new AppUser();
        normal.setUsername("ruleuser");
        normal.setPasswordHash(passwordEncoder.encode("secret123"));
        normal.setNickname("ruleuser");
        normal.setRole("USER");
        normal.setStatus(1);
        userMapper.insert(normal);
        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, normal.getId());

        AppUser admin = new AppUser();
        admin.setUsername("ruleadmin");
        admin.setPasswordHash(passwordEncoder.encode("secret123"));
        admin.setNickname("ruleadmin");
        admin.setRole("ADMIN");
        admin.setStatus(1);
        userMapper.insert(admin);
        adminSession = new MockHttpSession();
        adminSession.setAttribute(SessionKeys.LOGIN_USER_ID, admin.getId());
    }

    @Test
    void anonymousListShouldReturn401() throws Exception {
        mockMvc.perform(get("/admin/api/compat-rules"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(containsString("\"code\":401")));
    }

    @Test
    void normalUserListShouldReturn403() throws Exception {
        mockMvc.perform(get("/admin/api/compat-rules").session(userSession))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("\"code\":403")));
    }

    @Test
    void adminListShouldReturnSeededRules() throws Exception {
        mockMvc.perform(get("/admin/api/compat-rules").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(11));
    }

    @Test
    void updateCondThenReadShouldMatch() throws Exception {
        mockMvc.perform(put("/admin/api/compat-rules/FR-CP-09/cond")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cond\":\"{\\\"minScore2K\\\":60}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cond").value("{\"minScore2K\":60}"));

        mockMvc.perform(get("/admin/api/compat-rules").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code=='FR-CP-09')].cond").value("{\"minScore2K\":60}"));
    }

    @Test
    void updateEnabledThenReadShouldMatch() throws Exception {
        mockMvc.perform(put("/admin/api/compat-rules/FR-CP-09/enabled")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(0));

        mockMvc.perform(get("/admin/api/compat-rules").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code=='FR-CP-09')].enabled").value(0));
    }

    @Test
    void invalidCondShouldReturn400() throws Exception {
        mockMvc.perform(put("/admin/api/compat-rules/FR-CP-09/cond")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cond\":\"not-json\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("\"code\":400")));
    }

    @Test
    void previewMatchingSocketShouldReturnElevenResults() throws Exception {
        String body = """
                {
                  "selected": {
                    "CPU": {"category":"CPU","compatTags":"{\\"socket\\":\\"AM5\\"}","perfScore":70},
                    "MOTHERBOARD": {"category":"MOTHERBOARD","compatTags":"{\\"socket\\":\\"AM5\\"}"}
                  },
                  "quantities": {}
                }
                """;
        mockMvc.perform(post("/admin/api/compat-rules/preview")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(11))
                .andExpect(jsonPath("$.data[?(@.ruleCode=='FR-CP-01')].level").value("OK"));
    }

    @Test
    void previewEmptySelectedShouldHaveNoOk() throws Exception {
        mockMvc.perform(post("/admin/api/compat-rules/preview")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"selected\":{},\"quantities\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(11))
                .andExpect(jsonPath("$.data[?(@.level=='OK')]").isEmpty());
    }

    @Test
    void previewUnknownSlotShouldReturn400() throws Exception {
        String body = """
                {"selected": {"INVALID": {"category":"CPU","compatTags":"{}"}}, "quantities": {}}
                """;
        mockMvc.perform(post("/admin/api/compat-rules/preview")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("\"code\":400")));
    }
}
