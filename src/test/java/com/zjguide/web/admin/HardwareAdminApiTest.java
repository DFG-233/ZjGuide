package com.zjguide.web.admin;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 后台硬件管理接口集成测试（H05）：权限、CRUD、JSON 与必填键校验、前台即时生效。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HardwareAdminApiTest {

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
        userSession = sessionOf("hwuser", "USER");
        adminSession = sessionOf("hwadmin", "ADMIN");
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

    private String payload(String category, String brand, String model,
                           String params, String compatTags,
                           Integer perfScore, BigDecimal refPrice, Integer status) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("category", category);
        body.put("brand", brand);
        body.put("model", model);
        body.put("params", params);
        body.put("compatTags", compatTags);
        body.put("perfScore", perfScore);
        body.put("refPrice", refPrice);
        body.put("status", status);
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private long createAndGetId(String body) throws Exception {
        String json = mockMvc.perform(post("/admin/api/hardware").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Number id = JsonPath.read(json, "$.data.id");
        return id.longValue();
    }

    private String validCpuBody(String brand, String model, Integer status) {
        return payload("CPU", brand, model, "{\"cores\":8,\"threads\":16,\"baseClockGhz\":4.0}",
                "{\"socket\":\"AM5\",\"tdp\":65}", 70, new BigDecimal("1299.00"), status);
    }

    /**
     * 断言 400 并按 UTF-8 解码响应体。
     *
     * <p>JSON 响应不带 charset，MockMvc 默认按 ISO-8859-1 解码，直接 containsString 中文会误判。</p>
     */
    private String badRequestBody(MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(builder)
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void anonymousListShouldReturn401() throws Exception {
        mockMvc.perform(get("/admin/api/hardware"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(containsString("\"code\":401")));
    }

    @Test
    void normalUserListShouldReturn403() throws Exception {
        mockMvc.perform(get("/admin/api/hardware").session(userSession))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("\"code\":403")));
    }

    @Test
    void adminListShouldIncludeSeededHardware() throws Exception {
        mockMvc.perform(get("/admin/api/hardware").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(102))
                .andExpect(jsonPath("$.data[0].id").value(102))
                .andExpect(jsonPath("$.data[0].categoryLabel").value("散热器"));
    }

    @Test
    void listShouldFilterByCategoryStatusAndKeyword() throws Exception {
        mockMvc.perform(get("/admin/api/hardware").session(adminSession)
                        .param("category", "GPU"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(16));

        // 样本全部在售，下架过滤应为空
        mockMvc.perform(get("/admin/api/hardware").session(adminSession)
                        .param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/admin/api/hardware").session(adminSession)
                        .param("keyword", "Colorful"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5))
                .andExpect(jsonPath("$.data[0].id").value(66));
    }

    @Test
    void createShouldBeVisibleOnFrontendImmediately() throws Exception {
        long id = createAndGetId(validCpuBody("TestBrand", "Test CPU 9000", 1));

        mockMvc.perform(get("/api/hardware/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.brand").value("TestBrand"))
                .andExpect(jsonPath("$.data.model").value("Test CPU 9000"))
                .andExpect(jsonPath("$.data.status").value(1));

        mockMvc.perform(get("/api/hardware").param("category", "CPU").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(15));
    }

    @Test
    void createOffSaleShouldBeHiddenFromListButDetailAccessible() throws Exception {
        long id = createAndGetId(validCpuBody("TestBrand", "Test CPU OffSale", 0));

        mockMvc.perform(get("/api/hardware").param("category", "CPU").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(14));

        mockMvc.perform(get("/api/hardware/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(0));
    }

    @Test
    void createShouldRejectInvalidJson() throws Exception {
        String badParams = badRequestBody(post("/admin/api/hardware").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload("CPU", "TestBrand", "Bad Params", "not-json",
                        "{\"socket\":\"AM5\",\"tdp\":65}", 70, null, 1)));
        assertThat(badParams).contains("参数");

        String badTags = badRequestBody(post("/admin/api/hardware").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload("CPU", "TestBrand", "Bad Tags", null,
                        "[\"AM5\"]", 70, null, 1)));
        assertThat(badTags).contains("兼容标签");
    }

    @Test
    void createShouldRejectMissingRequiredCompatKey() throws Exception {
        String body = badRequestBody(post("/admin/api/hardware").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload("GPU", "TestBrand", "No Tdp GPU", "{\"vramGb\":8}",
                        "{\"lengthMm\":231,\"powerConnector8pinCount\":1}",
                        60, null, 1)));
        assertThat(body).contains("tdp");
    }

    @Test
    void createShouldRejectArrayKeyStoredAsString() throws Exception {
        String body = badRequestBody(post("/admin/api/hardware").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload("CASE", "TestBrand", "Bad FormFactors Case", null,
                        "{\"supportedFormFactors\":\"ATX\",\"maxGpuLengthMm\":330,\"maxCoolerHeightMm\":160}",
                        50, null, 1)));
        assertThat(body).contains("supportedFormFactors");
    }

    @Test
    void createShouldRejectDuplicateBrandAndModel() throws Exception {
        createAndGetId(validCpuBody("TestBrand", "Test CPU Duplicate", 1));

        String body = badRequestBody(post("/admin/api/hardware").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validCpuBody("TestBrand", "Test CPU Duplicate", 1)));
        assertThat(body).contains("已存在型号");
    }

    @Test
    void createShouldRejectInvalidFixedColumns() throws Exception {
        // 未知类目
        mockMvc.perform(post("/admin/api/hardware").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("FOO", "TestBrand", "Bad Category", null,
                                "{\"socket\":\"AM5\"}", 60, null, 1)))
                .andExpect(status().isBadRequest());

        // 性能分越界
        String badPerf = badRequestBody(post("/admin/api/hardware").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload("CPU", "TestBrand", "Bad Perf", null,
                        "{\"socket\":\"AM5\",\"tdp\":65}", 101, null, 1)));
        assertThat(badPerf).contains("性能分");

        // 参考价为 0
        String badPrice = badRequestBody(post("/admin/api/hardware").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload("CPU", "TestBrand", "Bad Price", null,
                        "{\"socket\":\"AM5\",\"tdp\":65}", 60, BigDecimal.ZERO, 1)));
        assertThat(badPrice).contains("参考价");

        // 状态非法
        String badStatus = badRequestBody(post("/admin/api/hardware").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload("CPU", "TestBrand", "Bad Status", null,
                        "{\"socket\":\"AM5\",\"tdp\":65}", 60, null, 2)));
        assertThat(badStatus).contains("状态");
    }

    @Test
    void updateRefPriceShouldChangeFrontendPriceImmediately() throws Exception {
        String body = payload("GPU", "Colorful", "战斧 GeForce RTX 5060 DUO 8GB",
                "{\"vramGb\":8,\"gpuChip\":\"RTX 5060\"}",
                "{\"lengthMm\":231,\"tdp\":145,\"powerConnector8pinCount\":1}",
                60, new BigDecimal("2599.00"), 1);

        mockMvc.perform(put("/admin/api/hardware/12").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refPrice").value(2599.00));

        // 京东快照已过期，前台最低价降级为参考价，改完应即时变化
        mockMvc.perform(get("/api/hardware/12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lowestPrice").value(2599.00))
                .andExpect(jsonPath("$.data.lowestStatus").value("REFERENCE_PRICE"));
    }

    @Test
    void updateUnknownIdShouldReturn404() throws Exception {
        mockMvc.perform(put("/admin/api/hardware/999999").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCpuBody("TestBrand", "Ghost", 1)))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("\"code\":404")));
    }

    @Test
    void updateStatusShouldHideFromFrontendListButKeepDetail() throws Exception {
        mockMvc.perform(put("/admin/api/hardware/12/status").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(0));

        mockMvc.perform(get("/api/hardware").param("category", "GPU").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(15));

        mockMvc.perform(get("/api/hardware/12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(0));
    }

    @Test
    void deleteShouldRejectWhenReferenced() throws Exception {
        // GPU 12 有京东报价与别名，不能物理删除
        String body = badRequestBody(delete("/admin/api/hardware/12").session(adminSession));
        assertThat(body).contains("下架");
    }

    @Test
    void deleteShouldRemoveUnreferencedHardware() throws Exception {
        long id = createAndGetId(validCpuBody("TestBrand", "Test CPU Delete", 1));

        mockMvc.perform(delete("/admin/api/hardware/" + id).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/hardware/" + id))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/admin/api/hardware/" + id).session(adminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminPageShouldRenderForAdminAndRedirectGuest() throws Exception {
        mockMvc.perform(get("/admin/hardware").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("硬件库管理")));

        mockMvc.perform(get("/admin/hardware"))
                .andExpect(status().is3xxRedirection());
    }
}
