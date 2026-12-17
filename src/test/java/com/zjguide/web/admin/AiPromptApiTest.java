package com.zjguide.web.admin;

import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AiPrompt;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AiPromptMapper;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.ai.AiPromptService;
import com.zjguide.service.ai.dto.AiPromptSaveRequest;
import com.zjguide.service.ai.dto.AiPromptView;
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

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * 提示词管理接口与页面测试（A07）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiPromptApiTest {

    private static final String CUSTOM = "自定义解析提示词：只输出 JSON，包含 budget 与 purpose 字段。";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AiPromptMapper promptMapper;

    @Autowired
    private AiPromptService promptService;

    private MockHttpSession userSession;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        AppUser normal = new AppUser();
        normal.setUsername("promptuser");
        normal.setPasswordHash(passwordEncoder.encode("secret123"));
        normal.setNickname("promptuser");
        normal.setRole("USER");
        normal.setStatus(1);
        userMapper.insert(normal);
        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, normal.getId());

        AppUser admin = new AppUser();
        admin.setUsername("promptadmin");
        admin.setPasswordHash(passwordEncoder.encode("secret123"));
        admin.setNickname("promptadmin");
        admin.setRole("ADMIN");
        admin.setStatus(1);
        userMapper.insert(admin);
        adminSession = new MockHttpSession();
        adminSession.setAttribute(SessionKeys.LOGIN_USER_ID, admin.getId());
    }

    private AiPromptView newParseVersion(String content) {
        AiPromptSaveRequest req = new AiPromptSaveRequest();
        req.setCode("PARSE");
        req.setContent(content);
        return promptService.createVersion(req);
    }

    @Test
    void anonymousShouldGet401AndRedirect() throws Exception {
        mockMvc.perform(get("/admin/api/ai-prompts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/api/ai-prompts/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/admin/api/ai-prompts").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/ai-prompts")).andExpect(status().is3xxRedirection());
    }

    @Test
    void normalUserShouldGet403() throws Exception {
        mockMvc.perform(get("/admin/api/ai-prompts").session(userSession)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/ai-prompts").session(userSession)).andExpect(status().isForbidden());
    }

    @Test
    void adminPageShouldRender() throws Exception {
        mockMvc.perform(get("/admin/ai-prompts").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/ai-prompts"));
    }

    @Test
    void adminListShouldFilterByCode() throws Exception {
        mockMvc.perform(get("/admin/api/ai-prompts").session(adminSession).param("code", "PARSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].code").value("PARSE"));
    }

    @Test
    void adminCreateThenEnableShouldWork() throws Exception {
        String body = "{\"code\":\"PARSE\",\"content\":\"" + CUSTOM + "\"}";
        mockMvc.perform(post("/admin/api/ai-prompts")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.enabled").value(0));

        AiPrompt created = promptMapper.selectList(null).stream()
                .filter(p -> CUSTOM.equals(p.getContent())).findFirst().orElseThrow();
        mockMvc.perform(put("/admin/api/ai-prompts/" + created.getId() + "/enable").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(1));
        mockMvc.perform(get("/admin/api/ai-prompts").session(adminSession).param("code", "PARSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.enabled==1)]", hasSize(1)));
    }

    @Test
    void invalidCodeOrContentShouldReturn400() throws Exception {
        mockMvc.perform(post("/admin/api/ai-prompts")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"UNKNOWN\",\"content\":\"" + CUSTOM + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(post("/admin/api/ai-prompts")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"PARSE\",\"content\":\"   \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingIdShouldReturn404() throws Exception {
        mockMvc.perform(get("/admin/api/ai-prompts/999999").session(adminSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/admin/api/ai-prompts/999999/enable").session(adminSession))
                .andExpect(status().isNotFound());
    }
}
