package com.zjguide.web.api;

import com.zjguide.domain.entity.Build;
import com.zjguide.domain.mapper.BuildMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B07 方案广场接口测试：游客匿名访问、筛选参数与参数校验。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BuildPlazaApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private BuildMapper buildMapper;

    @Test
    void anonymousPlazaShouldReturnPublicBuilds() throws Exception {
        newBuild("手工方案", "MANUAL", 1, "1500.00");
        newBuild("预置方案", "PRESET", 1, "1600.00");

        mockMvc.perform(get("/api/plaza")
                        .param("source", "MANUAL")
                        .param("minPrice", "1000")
                        .param("maxPrice", "2000")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("手工方案"))
                .andExpect(jsonPath("$.data.items[0].source").value("MANUAL"))
                .andExpect(jsonPath("$.data.items[0].shareCode").exists());
    }

    @Test
    void invalidPriceRangeShouldReturn400() throws Exception {
        mockMvc.perform(get("/api/plaza")
                        .param("minPrice", "2000")
                        .param("maxPrice", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    private void newBuild(String title, String source, int status, String price) {
        Build build = new Build();
        build.setUserId(1L);
        build.setTitle(title);
        build.setSource(source);
        build.setTotalPrice(new BigDecimal(price));
        build.setStatus(status);
        build.setShareCode(Build.newShareCode());
        build.setCreatedAt(LocalDateTime.now());
        build.setUpdatedAt(LocalDateTime.now());
        buildMapper.insert(build);
    }
}
