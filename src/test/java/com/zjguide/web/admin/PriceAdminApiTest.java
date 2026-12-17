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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 后台报价管理集成测试（P03）：权限、单条录入、按型号查看、CSV 逐行导入。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PriceAdminApiTest {

    private static final String HEADER = "hardwareId,platform,price,shop,url,fetchedAt";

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
        userSession = sessionOf("priceuser", "USER");
        adminSession = sessionOf("priceadmin", "ADMIN");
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

    private String recordPayload(Long hardwareId, String platform, String price,
                                 String shop, String url, String fetchedAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("hardwareId", hardwareId);
        body.put("platform", platform);
        body.put("price", price);
        body.put("shop", shop);
        body.put("url", url);
        body.put("fetchedAt", fetchedAt);
        try {
            return objectMapper.writeValueAsString(body);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "prices.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private JsonNode importCsv(String content) throws Exception {
        String body = okBody(multipart("/admin/api/prices/import")
                .file(csv(content))
                .session(adminSession));
        return objectMapper.readTree(body).path("data");
    }

    @Test
    void anonymousShouldReturn401() throws Exception {
        mockMvc.perform(get("/admin/api/prices").param("hardwareId", "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void normalUserShouldReturn403() throws Exception {
        mockMvc.perform(get("/admin/api/prices").param("hardwareId", "1").session(userSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void recordSinglePriceShouldBeFreshOnFrontend() throws Exception {
        // 型号 4 原本没有任何报价快照
        mockMvc.perform(post("/admin/api/prices").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(recordPayload(4L, "jd", "999.00", "京东自营",
                                "https://item.jd.com/4.html", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.platform").value("JD"))
                .andExpect(jsonPath("$.data.price").value(999.00))
                .andExpect(jsonPath("$.data.expired").value(false));

        mockMvc.perform(get("/admin/api/prices").param("hardwareId", "4").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].platform").value("JD"));

        mockMvc.perform(get("/api/hardware/4/prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.platforms[0].platform").value("JD"))
                .andExpect(jsonPath("$.data.platforms[0].status").value("FRESH"))
                .andExpect(jsonPath("$.data.platforms[0].price").value(999.00))
                .andExpect(jsonPath("$.data.lowestPrice").value(999.00));
    }

    @Test
    void recordShouldRejectInvalidInput() throws Exception {
        mockMvc.perform(post("/admin/api/prices").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(recordPayload(999999L, "JD", "100", null, null, null)))
                .andExpect(status().isNotFound());

        String badPlatform = badRequestBody(post("/admin/api/prices").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(recordPayload(1L, "AMAZON", "100", null, null, null)));
        assertThat(badPlatform).contains("platform");

        String zeroPrice = badRequestBody(post("/admin/api/prices").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(recordPayload(1L, "JD", "0", null, null, null)));
        assertThat(zeroPrice).contains("price");

        String futureTime = badRequestBody(post("/admin/api/prices").session(adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(recordPayload(1L, "JD", "100", null, null,
                        LocalDateTime.now().plusDays(1).truncatedTo(ChronoUnit.SECONDS).toString())));
        assertThat(futureTime).contains("采集时间");
    }

    @Test
    void listShouldRejectMissingOrUnknownHardware() throws Exception {
        String missing = badRequestBody(get("/admin/api/prices").session(adminSession));
        assertThat(missing).contains("请选择型号");

        mockMvc.perform(get("/admin/api/prices").param("hardwareId", "999999").session(adminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void importShouldSkipDirtyRowsAndReportLine() throws Exception {
        String content = String.join("\n",
                HEADER,
                "1,JD,1999.00,京东自营,https://item.jd.com/1.html,",
                "1,TAOBAO,1899.50,淘宝店,,",
                "1,PDD,-5,拼多多店,,",
                "");

        JsonNode result = importCsv(content);
        assertThat(result.path("total").asInt()).isEqualTo(3);
        assertThat(result.path("success").asInt()).isEqualTo(2);
        assertThat(result.path("failed").asInt()).isEqualTo(1);
        assertThat(result.path("errors").size()).isEqualTo(1);
        assertThat(result.path("errors").get(0).path("line").asInt()).isEqualTo(4);
        assertThat(result.path("errors").get(0).path("reason").asText()).contains("price");

        mockMvc.perform(get("/admin/api/prices").param("hardwareId", "1").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(get("/api/hardware/1/prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.platforms[0].status").value("FRESH"))
                .andExpect(jsonPath("$.data.platforms[0].price").value(1999.00))
                .andExpect(jsonPath("$.data.platforms[1].price").value(1899.50));
    }

    @Test
    void importShouldRejectBadHeaderAndEmptyFile() throws Exception {
        String badHeader = badRequestBody(multipart("/admin/api/prices/import")
                .file(csv("id,platform,price\n1,JD,100\n"))
                .session(adminSession));
        assertThat(badHeader).contains("表头");

        String empty = badRequestBody(multipart("/admin/api/prices/import")
                .file(csv(""))
                .session(adminSession));
        assertThat(empty).contains("没有内容");

        String headerOnly = badRequestBody(multipart("/admin/api/prices/import")
                .file(csv(HEADER + "\n"))
                .session(adminSession));
        assertThat(headerOnly).contains("没有数据行");
    }

    @Test
    void importShouldReportColumnCountAndUnknownHardwareRows() throws Exception {
        String content = String.join("\n",
                HEADER,
                "1,JD,1999.00,店铺",
                "999999,JD,100,不存在,,",
                "1,AMAZON,100,平台错,,",
                "");

        JsonNode result = importCsv(content);
        assertThat(result.path("total").asInt()).isEqualTo(3);
        assertThat(result.path("success").asInt()).isEqualTo(0);
        assertThat(result.path("failed").asInt()).isEqualTo(3);
        assertThat(result.path("errors").get(0).path("reason").asText()).contains("列数");
        assertThat(result.path("errors").get(1).path("reason").asText()).contains("硬件不存在");
        assertThat(result.path("errors").get(2).path("reason").asText()).contains("platform");
    }

    @Test
    void importShouldSupportBomCrlfAndQuotedComma() throws Exception {
        String content = "\uFEFF" + HEADER + "\r\n"
                + "1,JD,1999.00,\"京东,自营\",,\r\n";

        JsonNode result = importCsv(content);
        assertThat(result.path("total").asInt()).isEqualTo(1);
        assertThat(result.path("success").asInt()).isEqualTo(1);

        mockMvc.perform(get("/admin/api/prices").param("hardwareId", "1").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].shop").value("京东,自营"));
    }

    @Test
    void importShouldRejectUnclosedQuote() throws Exception {
        String body = badRequestBody(multipart("/admin/api/prices/import")
                .file(csv(HEADER + "\n1,JD,1999.00,\"京东自营,,\n"))
                .session(adminSession));
        assertThat(body).contains("引号");
    }

    @Test
    void pageShouldRenderForAdminAndRedirectGuest() throws Exception {
        String body = okBody(get("/admin/price").session(adminSession));
        assertThat(body).contains("报价管理");

        mockMvc.perform(get("/admin/price"))
                .andExpect(status().is3xxRedirection());
    }
}
