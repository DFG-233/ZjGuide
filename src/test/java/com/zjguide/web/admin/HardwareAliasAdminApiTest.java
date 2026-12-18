package com.zjguide.web.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 型号别名管理集成测试（H03，FR-HW-06 / FR-AD-04）：权限、增删、数量上限、归一化冲突。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HardwareAliasAdminApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private MockHttpSession userSession;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        userSession = sessionOf("aliasuser", "USER");
        adminSession = sessionOf("aliasadmin", "ADMIN");
    }

    private MockHttpSession sessionOf(String username, String role) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname(username);
        user.setRole(role);
        user.setStatus(1);
        userMapper.insert(user);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());
        return session;
    }

    private String okBody(MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(builder)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String badRequestBody(MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(builder)
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String aliasPayload(String alias) throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of("alias", alias));
    }

    @Test
    void anonymousShouldReturn401AndNormalUser403() throws Exception {
        mockMvc.perform(get("/admin/api/hardware/12/aliases"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        mockMvc.perform(get("/admin/api/hardware/12/aliases").session(userSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void listShouldReturnSeededAliases() throws Exception {
        mockMvc.perform(get("/admin/api/hardware/12/aliases").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].hardwareId").value(12));
    }

    @Test
    void addAliasShouldBeSearchableImmediately() throws Exception {
        // 型号 12 已有 3 个别名，先删一个再补
        String listBody = okBody(get("/admin/api/hardware/12/aliases").session(adminSession));
        long removableId = objectMapper.readTree(listBody).path("data").get(0).path("id").asLong();
        mockMvc.perform(delete("/admin/api/hardware/12/aliases/" + removableId).session(adminSession))
                .andExpect(status().isOk());

        String body = okBody(post("/admin/api/hardware/12/aliases").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aliasPayload("七彩虹战斧显卡")));
        JsonNode alias = objectMapper.readTree(body).path("data");
        assertThat(alias.path("aliasNorm").asText()).isEqualTo("七彩虹战斧显卡");

        mockMvc.perform(get("/admin/api/hardware/12/aliases").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        // 「显卡」只出现在新别名里，型号与品牌都不含
        mockMvc.perform(get("/api/hardware").param("keyword", "显卡").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(12));
    }

    @Test
    void addShouldRejectFourthAlias() throws Exception {
        String body = badRequestBody(post("/admin/api/hardware/12/aliases").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aliasPayload("第四个别名")));
        assertThat(body).contains("最多 3 个");
    }

    @Test
    void addShouldRejectNormalizedConflict() throws Exception {
        // 7700x3d 已被型号 1 占用
        String body = badRequestBody(post("/admin/api/hardware/12/aliases").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aliasPayload("7700X3D")));
        assertThat(body).contains("已被占用");
    }

    @Test
    void addShouldRejectBlankOrTooLongAlias() throws Exception {
        String blank = badRequestBody(post("/admin/api/hardware/12/aliases").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aliasPayload("   ")));
        assertThat(blank).contains("不能为空");

        String dashesOnly = badRequestBody(post("/admin/api/hardware/12/aliases").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aliasPayload("---")));
        assertThat(dashesOnly).contains("不能为空");

        String tooLong = badRequestBody(post("/admin/api/hardware/12/aliases").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aliasPayload("a".repeat(121))));
        assertThat(tooLong).contains("120");
    }

    @Test
    void unknownHardwareShouldReturn404() throws Exception {
        mockMvc.perform(get("/admin/api/hardware/999999/aliases").session(adminSession))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/admin/api/hardware/999999/aliases").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aliasPayload("别名")))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteShouldRespectOwnership() throws Exception {
        // 取型号 13 的第一个别名，用型号 12 的路径删除应 404
        String listBody = okBody(get("/admin/api/hardware/13/aliases").session(adminSession));
        long foreignAliasId = objectMapper.readTree(listBody).path("data").get(0).path("id").asLong();

        mockMvc.perform(delete("/admin/api/hardware/12/aliases/" + foreignAliasId).session(adminSession))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/admin/api/hardware/13/aliases/" + foreignAliasId).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/admin/api/hardware/13/aliases").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }
}
