package com.zjguide.web.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildSaveCommand;
import com.zjguide.service.price.PriceService;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * U04 流程测试：我的配置页面使用的 B03/B04 接口。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MyBuildApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceService priceService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession ownerSession;
    private MockHttpSession otherSession;
    private Long cpu;

    @BeforeEach
    void setUp() {
        AppUser owner = newUser("u04owner");
        ownerSession = new MockHttpSession();
        ownerSession.setAttribute(SessionKeys.LOGIN_USER_ID, owner.getId());
        AppUser other = newUser("u04other");
        otherSession = new MockHttpSession();
        otherSession.setAttribute(SessionKeys.LOGIN_USER_ID, other.getId());

        cpu = newHardware("CPU", "{}", "1000.00");
    }

    @Test
    void listShouldOnlyReturnOwnBuilds() throws Exception {
        createBuild(ownerSession, "我的方案", 1);
        createBuild(otherSession, "他人方案", 1);

        mockMvc.perform(get("/api/build").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("我的方案"));
    }

    @Test
    void saveAiDraftAsMyBuildShouldWork() throws Exception {
        BuildSaveCommand command = new BuildSaveCommand("AI 方案 1", "AI", 0,
                List.of(new BuildItemInput(cpu, "CPU", 1)));
        mockMvc.perform(post("/api/build").session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(command)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("AI"))
                .andExpect(jsonPath("$.data.status").value(0))
                .andExpect(jsonPath("$.data.shareCode").isNotEmpty());
    }

    @Test
    void publishDraftThenUnpublishShouldAffectShareCode() throws Exception {
        JsonNode created = createBuild(ownerSession, "草稿方案", 0);
        long id = created.at("/data/id").asLong();
        String shareCode = created.at("/data/shareCode").asText();
        String items = "[{\"hardwareId\":" + cpu + ",\"category\":\"CPU\",\"qty\":1}]";

        mockMvc.perform(get("/api/share/" + shareCode)).andExpect(status().isNotFound());

        mockMvc.perform(put("/api/build/" + id).session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"草稿方案\",\"source\":\"MANUAL\",\"status\":1,\"items\":" + items + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.shareCode").value(shareCode));
        mockMvc.perform(get("/api/share/" + shareCode)).andExpect(status().isOk());

        mockMvc.perform(put("/api/build/" + id).session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"草稿方案\",\"source\":\"MANUAL\",\"status\":0,\"items\":" + items + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/share/" + shareCode)).andExpect(status().isNotFound());
    }

    @Test
    void otherUserShouldNotEditOrDelete() throws Exception {
        JsonNode created = createBuild(ownerSession, "本人方案", 0);
        long id = created.at("/data/id").asLong();

        mockMvc.perform(put("/api/build/" + id).session(otherSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(command("篡改", 0))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(delete("/api/build/" + id).session(otherSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteShouldRemoveFromMyList() throws Exception {
        JsonNode created = createBuild(ownerSession, "待删除", 0);
        long id = created.at("/data/id").asLong();

        mockMvc.perform(delete("/api/build/" + id).session(ownerSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/build").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void emptyItemsShouldReturn400() throws Exception {
        mockMvc.perform(put("/api/build/1").session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"空明细\",\"source\":\"MANUAL\",\"status\":0,\"items\":[]}"))
                .andExpect(status().isBadRequest());
    }

    private AppUser newUser(String prefix) {
        AppUser user = new AppUser();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        user.setUsername(prefix + "-" + suffix);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname(prefix);
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    private Long newHardware(String category, String compatTags, String price) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("U04Brand");
        hardware.setModel(category + "-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(50);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        priceService.recordSnapshot(hardware.getId(), "JD", new BigDecimal(price),
                "测试店铺", null, LocalDateTime.now());
        return hardware.getId();
    }

    private BuildSaveCommand command(String title, int status) {
        return new BuildSaveCommand(title, "MANUAL", status,
                List.of(new BuildItemInput(cpu, "CPU", 1)));
    }

    private JsonNode createBuild(MockHttpSession session, String title, int status) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/build").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(command(title, status))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
