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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * B04 接口与页面测试：游客匿名访问、可见范围与页面渲染。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ShareApiTest {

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
    private Long cpu;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        user.setUsername("b04api-" + suffix);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("b04api");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        ownerSession = new MockHttpSession();
        ownerSession.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());

        cpu = newHardware("CPU", "{}", "1000.00");
    }

    @Test
    void anonymousCanReadPublicBuildByShareCode() throws Exception {
        String code = createBuild("公开方案", 1);

        mockMvc.perform(get("/api/share/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.title").value("公开方案"))
                .andExpect(jsonPath("$.data.shareCode").value(code))
                .andExpect(jsonPath("$.data.items.length()").value(1));
    }

    @Test
    void anonymousCannotReadDraftBuild() throws Exception {
        String code = createBuild("草稿方案", 0);

        mockMvc.perform(get("/api/share/" + code))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void unknownCodeShouldReturn404() throws Exception {
        mockMvc.perform(get("/api/share/nonesuchcode"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void anonymousCanOpenSharePageForPublicBuild() throws Exception {
        String code = createBuild("页面公开方案", 1);

        mockMvc.perform(get("/share/" + code))
                .andExpect(status().isOk())
                .andExpect(view().name("share"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("页面公开方案")));
    }

    @Test
    void sharePageOfDraftShouldBe404() throws Exception {
        String code = createBuild("页面草稿", 0);

        mockMvc.perform(get("/share/" + code))
                .andExpect(status().isNotFound());
    }

    /** 通过 B03 的创建接口造一份方案，返回其分享码。 */
    private String createBuild(String title, int status) throws Exception {
        BuildItemInput item = new BuildItemInput(cpu, "CPU", 1);
        BuildSaveCommand command = new BuildSaveCommand(title, "MANUAL", status, List.of(item));
        MvcResult result = mockMvc.perform(post("/api/build")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(command)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.at("/data/shareCode").asText();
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
}
