package com.zjguide.web.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.price.PriceService;
import com.zjguide.service.ai.llm.LlmTransport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R05 推荐全链路验收测试（端到端，不 mock 推荐服务）。
 *
 * <p>对应需求规格第 10 条验收标准第 8 点：登录后输入「5000 块钱以内办公电脑」得到 3 套方案，
 * 均 ≤ 预算、0 阻断、型号全部在库、解释文案无库外型号；并覆盖无解提示、降级可用与补全。
 * 通过 {@link MockBean} {@link LlmTransport} 兜底，确保任何触网路径都被拦截。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiRecommendAcceptanceTest {

    private static final int BUDGET = 5000;
    /** 故意不放进目录的库外型号，用于断言解释文案不含它。 */
    private static final String OUT_OF_CATALOG_MODEL = "RTX-4090-OUT-OF-CATALOG";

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

    /** 兜底拦截模型调用：验收过程不应发真实网络请求。 */
    @MockBean
    private LlmTransport llmTransport;

    private MockHttpSession session;
    /** 本测试目录内全部在库硬件 id，用于「型号全部在库」断言。 */
    private final Set<Long> catalogIds = new HashSet<>();

    @BeforeEach
    void setUp() {
        session = loginUser();
        // 隔离：下架种子硬件，避免其过期参考价/库外型号干扰验收断言（事务回滚，不影响其他测试）
        for (Hardware seeded : hardwareMapper.selectList(null)) {
            seeded.setStatus(0);
            hardwareMapper.updateById(seeded);
        }
        seedCompatibleCatalog();
    }

    @Test
    void officeBuildShouldReturnThreeBuildsWithinBudgetZeroBlockAndInStock() throws Exception {
        // 已确认需求直接生成，跳过解析阶段；confidence=1.0 视为完整
        MvcResult result = mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmedRequest(BUDGET, "OFFICE").replace("__WITH_MONITOR__", "true")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stage").value("RECOMMENDED"))
                .andExpect(jsonPath("$.data.builds.length()").value(3))
                // 无模型配置时解释降级为模板，仍可用且给出提示
                .andExpect(jsonPath("$.data.explanationFallback").value(true))
                .andExpect(jsonPath("$.data.explanationNotice").value("部分选型理由使用模板文案"))
                .andReturn();

        JsonNode builds = objectMapper.readTree(result.getResponse().getContentAsString())
                .at("/data/builds");

        for (JsonNode build : builds) {
            // 验收：总价 ≤ 预算
            BigDecimal total = build.get("totalPrice").decimalValue();
            assertTrue(total.compareTo(BigDecimal.valueOf(BUDGET)) <= 0,
                    "总价应 ≤ 预算，实际 " + total);

            // 验收：0 阻断
            JsonNode compat = build.get("compatResults");
            if (compat != null) {
                compat.forEach(r -> assertFalse("BLOCK".equals(r.get("level").asText()),
                        "推荐结果不应含 BLOCK，实际 " + r.toString()));
            }

            // 验收：型号全部在库（picks 里每个硬件 id 必须来自本测试目录）
            JsonNode picks = build.get("picks");
            assertTrue(picks != null && picks.size() >= 8, "九槽位方案应至少选中 8 件");
            picks.fields().forEachRemaining(entry -> {
                long hardwareId = entry.getValue().get("hardwareId").asLong();
                assertTrue(catalogIds.contains(hardwareId),
                        "推荐型号必须在库，库外 id=" + hardwareId);
            });

            // 验收：解释文案无库外型号
            JsonNode explanations = build.get("explanations");
            if (explanations != null) {
                explanations.fields().forEachRemaining(entry -> {
                    String text = entry.getValue().asText();
                    assertFalse(text.contains(OUT_OF_CATALOG_MODEL),
                            "解释文案不得含库外型号：" + text);
                });
            }
        }
    }

    @Test
    void textInputShouldFirstAskUserToConfirmRequirement() throws Exception {
        // 两阶段第一步：只传文本，解析出需求后先回显让用户确认，不直接生成
        String body = "{\"text\":\"我想配一个5000块钱以内办公电脑\"}";
        mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stage").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.notice").value("请确认需求无误后生成方案"))
                .andExpect(jsonPath("$.data.builds.length()").value(0))
                .andExpect(jsonPath("$.data.requirement.budget").value(5000));
    }

    @Test
    void unreachableBudgetShouldReturnNoSolutionNotice() throws Exception {
        // 预算 1 元，低于任何槽位可承受价格，必然无解
        mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmedRequest(1, "OFFICE").replace("__WITH_MONITOR__", "false")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stage").value("RECOMMENDED"))
                .andExpect(jsonPath("$.data.builds.length()").value(0))
                .andExpect(jsonPath("$.data.notice").value("当前预算与条件下没有可用方案，请调整预算或需求后重试"));
    }

    @Test
    void lowConfidenceShouldAskForMoreInfo() throws Exception {
        // budget/purpose 齐全但置信度低 → 提示补更具体描述，不擅自生成
        String body = "{\"requirement\":{\"budget\":5000,\"purpose\":\"OFFICE\","
                + "\"confidence\":0.3,\"withMonitor\":false}}";
        mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stage").value("NEED_MORE_INFO"))
                .andExpect(jsonPath("$.data.notice").value("还需要补充：更具体的需求描述"))
                .andExpect(jsonPath("$.data.requirement.missingFields[0]").value("description"));
    }

    @Test
    void lowConfidenceWithMissingBudgetAndPurposeShouldAskBoth() throws Exception {
        String body = "{\"requirement\":{\"confidence\":0.3,\"withMonitor\":false}}";
        mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("NEED_MORE_INFO"))
                .andExpect(jsonPath("$.data.notice").value("还需要补充：预算、用途（办公/游戏/剪辑）"));
    }

    // ---------- 夹具 ----------

    private MockHttpSession loginUser() {
        AppUser user = new AppUser();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        user.setUsername("r05-" + suffix);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("r05");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());
        return session;
    }

    /**
     * 造一个九槽位全部兼容、各 2 个候选、价格远低于槽位预算的目录，
     * 保证「5000 元办公」能稳定产出 ≥3 套 0 阻断方案。
     */
    private void seedCompatibleCatalog() {
        catalogIds.clear();
        // 每个槽位 (类别, 兼容标签, [价格1, 价格2])
        Object[][] spec = {
                {"CPU", "{\"socket\":\"AM5\",\"tdp\":65}", new int[]{399, 499}},
                {"MOTHERBOARD", "{\"socket\":\"AM5\",\"memoryType\":\"DDR5\",\"formFactor\":\"MATX\",\"m2Slots\":2}", new int[]{299, 359}},
                {"RAM", "{\"memoryType\":\"DDR5\"}", new int[]{199, 249}},
                {"GPU", "{\"lengthMm\":200,\"tdp\":120,\"powerConnector8pinCount\":1}", new int[]{299, 399}},
                {"SSD", "{\"interface\":\"M2\"}", new int[]{199, 259}},
                {"PSU", "{\"wattage\":550,\"pcie8pinCount\":2}", new int[]{199, 249}},
                {"CASE", "{\"supportedFormFactors\":[\"MATX\"],\"maxGpuLengthMm\":350,\"maxCoolerHeightMm\":170}", new int[]{149, 189}},
                {"COOLER", "{\"heightMm\":150,\"supportedSockets\":[\"AM5\"]}", new int[]{99, 129}},
                {"MONITOR", "{\"resolution\":\"1080P\"}", new int[]{299, 399}},
        };
        for (Object[] row : spec) {
            String category = (String) row[0];
            String compatTags = (String) row[1];
            int[] prices = (int[]) row[2];
            for (int i = 0; i < prices.length; i++) {
                Hardware hardware = newHardware(category, compatTags, i);
                priceService.recordSnapshot(hardware.getId(), "JD",
                        BigDecimal.valueOf(prices[i]), "验收店铺", null, LocalDateTime.now());
                catalogIds.add(hardware.getId());
            }
        }
    }

    private Hardware newHardware(String category, String compatTags, int variant) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("验收品牌" + variant);
        hardware.setModel(category + "-R05-" + variant + "-" + UUID.randomUUID().toString().substring(0, 5));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(60 + variant * 10);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        return hardware;
    }

    private String confirmedRequest(int budget, String purpose) {
        return "{\"requirement\":{\"budget\":" + budget + ",\"purpose\":\"" + purpose
                + "\",\"confidence\":1.0,\"withMonitor\":__WITH_MONITOR__}}";
    }
}
