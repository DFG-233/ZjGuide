package com.zjguide.web.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.engine.CandidateHardware;
import com.zjguide.engine.RecommendedBuild;
import com.zjguide.engine.Slot;
import com.zjguide.service.RecommendResultService;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.ai.dto.AiRecommendRequest;
import com.zjguide.service.price.PriceStatus;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R04 接入测试：AI 推荐 API 在确认阶段填充真实方案（mock R04 服务，只验证接线）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiApiRecommendTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private RecommendResultService recommendResultService;

    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        user.setUsername("r04api-" + suffix);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("r04api");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());
    }

    @Test
    void confirmedRequestShouldReturnRecommendedBuilds() throws Exception {
        when(recommendResultService.recommend(any())).thenReturn(List.of(sampleBuild()));

        AiRequirement req = new AiRequirement();
        req.setBudget(5000);
        req.setPurpose(com.zjguide.service.ai.Purpose.GAMING);
        req.setConfidence(0.9);
        AiRecommendRequest body = new AiRecommendRequest();
        body.setRequirement(req);

        mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stage").value("RECOMMENDED"))
                .andExpect(jsonPath("$.data.builds.length()").value(1))
                .andExpect(jsonPath("$.data.builds[0].score").value(88.0))
                .andExpect(jsonPath("$.data.builds[0].explanations.CPU").value("CPU选 B M1，预算内当前可用。"));
    }

    @Test
    void noSolutionShouldReturnEmptyBuildsWithNotice() throws Exception {
        when(recommendResultService.recommend(any())).thenReturn(List.of());

        AiRequirement req = new AiRequirement();
        req.setBudget(5000);
        req.setPurpose(com.zjguide.service.ai.Purpose.GAMING);
        req.setConfidence(0.9);
        AiRecommendRequest body = new AiRecommendRequest();
        body.setRequirement(req);

        mockMvc.perform(post("/api/ai/recommend")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stage").value("RECOMMENDED"))
                .andExpect(jsonPath("$.data.builds.length()").value(0))
                .andExpect(jsonPath("$.data.notice").value("当前预算与条件下没有可用方案，请调整预算或需求后重试"));
    }

    private RecommendedBuild sampleBuild() {
        EnumMap<Slot, CandidateHardware> picks = new EnumMap<>(Slot.class);
        picks.put(Slot.CPU, new CandidateHardware(1L, Slot.CPU, "B", "M1",
                BigDecimal.valueOf(1000), PriceStatus.FRESH, 50, false));
        Map<Slot, String> explanations = new EnumMap<>(Slot.class);
        explanations.put(Slot.CPU, "CPU选 B M1，预算内当前可用。");
        return new RecommendedBuild(picks, BigDecimal.valueOf(1000), 88.0, List.of(), explanations, 0);
    }
}
