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
 * B03 接口测试：登录、参数校验与 CRUD 全流程。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BuildApiTest {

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

    private MockHttpSession session;
    private Long cpu;
    private Long gpu;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        user.setUsername("b03api-" + suffix);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("b03api");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());

        cpu = newHardware("CPU", "{\"socket\":\"AM5\"}", "1000.00");
        gpu = newHardware("GPU", "{}", "2500.00");
    }

    @Test
    void anonymousCreateShouldReturn401() throws Exception {
        mockMvc.perform(post("/api/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(command("匿名方案", 0, item(cpu, "CPU", 1)))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void crudFlowShouldWorkForOwner() throws Exception {
        MvcResult createdResult = mockMvc.perform(post("/api/build")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(command("接口方案", 0, item(cpu, "CPU", 1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.shareCode").isNotEmpty())
                .andExpect(jsonPath("$.data.totalPrice").value(1000.00))
                .andReturn();
        JsonNode created = objectMapper.readTree(createdResult.getResponse().getContentAsString());
        long id = created.at("/data/id").asLong();
        String shareCode = created.at("/data/shareCode").asText();

        mockMvc.perform(get("/api/build").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(put("/api/build/" + id)
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(command("已编辑", 1, item(gpu, "GPU", 1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("已编辑"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.shareCode").value(shareCode))
                .andExpect(jsonPath("$.data.totalPrice").value(2500.00));

        mockMvc.perform(delete("/api/build/" + id).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/build/" + id).session(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void invalidCategoryShouldReturn400() throws Exception {
        mockMvc.perform(post("/api/build")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(command("非法槽位", 0, item(cpu, "INVALID", 1)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    private Long newHardware(String category, String compatTags, String price) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("ApiBrand");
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

    private BuildItemInput item(Long hardwareId, String category, Integer qty) {
        return new BuildItemInput(hardwareId, category, qty);
    }

    private BuildSaveCommand command(String title, Integer status, BuildItemInput... items) {
        return new BuildSaveCommand(title, "MANUAL", status, List.of(items));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
