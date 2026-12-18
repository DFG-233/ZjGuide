package com.zjguide.web.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.entity.Favorite;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.domain.mapper.FavoriteMapper;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * U05 收藏接口测试：权限、幂等与我的收藏列表。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FavoriteApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private FavoriteMapper favoriteMapper;
    @Autowired
    private PriceService priceService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession ownerSession;
    private Long cpu;

    @BeforeEach
    void setUp() {
        AppUser owner = newUser("u05api");
        ownerSession = new MockHttpSession();
        ownerSession.setAttribute(SessionKeys.LOGIN_USER_ID, owner.getId());
        cpu = newHardware();
    }

    @Test
    void anonymousShouldGet401() throws Exception {
        mockMvc.perform(post("/api/build/1/favorite")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/build/1/favorite")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/build/1/favorite")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/favorite/list")).andExpect(status().isUnauthorized());
    }

    @Test
    void favoriteFlowShouldBeIdempotent() throws Exception {
        long id = createBuild();

        mockMvc.perform(post("/api/build/" + id + "/favorite").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.favorited").value(true));
        mockMvc.perform(post("/api/build/" + id + "/favorite").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.favorited").value(true));
        mockMvc.perform(get("/api/build/" + id + "/favorite").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.favorited").value(true));
        mockMvc.perform(get("/api/favorite/list").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(delete("/api/build/" + id + "/favorite").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.favorited").value(false));
        mockMvc.perform(delete("/api/build/" + id + "/favorite").session(ownerSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/favorite/list").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void listCountShouldNotDuplicate() throws Exception {
        long id = createBuild();
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/build/" + id + "/favorite").session(ownerSession)).andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/favorite/list").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void missingBuildShouldReturn404() throws Exception {
        mockMvc.perform(post("/api/build/999999/favorite").session(ownerSession))
                .andExpect(status().isNotFound());
    }

    private long createBuild() throws Exception {
        BuildSaveCommand cmd = new BuildSaveCommand("收藏方案", "MANUAL", 0,
                List.of(new BuildItemInput(cpu, "CPU", 1)));
        MvcResult result = mockMvc.perform(post("/api/build").session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cmd)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.at("/data/id").asLong();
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

    private Long newHardware() {
        Hardware hardware = new Hardware();
        hardware.setCategory("CPU");
        hardware.setBrand("U05ApiBrand");
        hardware.setModel("CPU-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags("{}");
        hardware.setPerfScore(50);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        priceService.recordSnapshot(hardware.getId(), "JD", new BigDecimal("1000.00"),
                "测试店铺", null, LocalDateTime.now());
        return hardware.getId();
    }
}
