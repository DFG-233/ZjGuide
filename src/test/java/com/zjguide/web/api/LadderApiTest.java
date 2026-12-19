package com.zjguide.web.api;

import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 性能天梯图集成测试（P04，FR-LD-01 / 02 / 03）：排序、分档、关键参数、价格口径与下架过滤。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LadderApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HardwareMapper hardwareMapper;

    @Test
    void cpuLadderShouldBeSortedByScoreDescending() throws Exception {
        mockMvc.perform(get("/api/ladder").param("category", "CPU"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.category").value("CPU"))
                .andExpect(jsonPath("$.data.categoryLabel").value("处理器"))
                .andExpect(jsonPath("$.data.rows.length()").value(14))
                // 性能分 97 / 93 / 90 / 87 为新入库的高端 CPU
                .andExpect(jsonPath("$.data.rows[0].id").value(33))
                .andExpect(jsonPath("$.data.rows[1].id").value(30))
                .andExpect(jsonPath("$.data.rows[2].id").value(37))
                .andExpect(jsonPath("$.data.rows[3].id").value(38))
                .andExpect(jsonPath("$.data.rows[13].id").value(34));
    }

    @Test
    void tierShouldFollowFixedScoreBands() throws Exception {
        mockMvc.perform(get("/api/ladder").param("category", "CPU"))
                .andExpect(jsonPath("$.data.rows[0].tier").value(1))
                .andExpect(jsonPath("$.data.rows[0].tierLabel").value("第一档"))
                .andExpect(jsonPath("$.data.rows[9].tier").value(2))
                .andExpect(jsonPath("$.data.rows[12].tier").value(3));

        // GPU：最低分 30 → 第四档
        mockMvc.perform(get("/api/ladder").param("category", "GPU"))
                .andExpect(jsonPath("$.data.rows[15].perfScore").value(30))
                .andExpect(jsonPath("$.data.rows[15].tier").value(4))
                .andExpect(jsonPath("$.data.rows[15].tierLabel").value("第四档"));
    }

    @Test
    void keyParamsShouldUseDictionaryLabelsAndUnits() throws Exception {
        mockMvc.perform(get("/api/ladder").param("category", "CPU"))
                .andExpect(jsonPath("$.data.rows[0].keyParams.length()").value(3))
                .andExpect(jsonPath("$.data.rows[0].keyParams[0].label").value("核心数"))
                .andExpect(jsonPath("$.data.rows[0].keyParams[0].value").value("16 核"))
                .andExpect(jsonPath("$.data.rows[0].keyParams[1].label").value("线程数"))
                .andExpect(jsonPath("$.data.rows[0].keyParams[2].value").value("4.3 GHz"));
    }

    @Test
    void priceShouldFollowPricingService() throws Exception {
        // CPU 最高分 9950X 的京东快照已过期，降级参考价 4599
        mockMvc.perform(get("/api/ladder").param("category", "CPU"))
                .andExpect(jsonPath("$.data.rows[0].price").value(4599.00))
                .andExpect(jsonPath("$.data.rows[0].priceStatus").value("REFERENCE_PRICE"));

        // GPU 无参考价的 RX 6400 仍为无价件
        mockMvc.perform(get("/api/ladder").param("category", "GPU"))
                .andExpect(jsonPath("$.data.rows[15].id").value(14))
                .andExpect(jsonPath("$.data.rows[15].price").value(nullValue()))
                .andExpect(jsonPath("$.data.rows[15].priceStatus").value("UNAVAILABLE"));
    }

    @Test
    void missingOrUnknownCategoryShouldReturn400() throws Exception {
        mockMvc.perform(get("/api/ladder"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(get("/api/ladder").param("category", "FOO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void offSaleHardwareShouldBeExcluded() throws Exception {
        Hardware hardware = hardwareMapper.selectById(1L);
        hardware.setStatus(0);
        hardwareMapper.updateById(hardware);

        mockMvc.perform(get("/api/ladder").param("category", "CPU"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows.length()").value(13))
                .andExpect(jsonPath("$.data.rows[0].id").value(33));
    }

    @Test
    void allOffSaleShouldReturnEmptyRows() throws Exception {
        List<Hardware> gpus = hardwareMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Hardware>()
                .eq(Hardware::getCategory, "GPU"));
        for (Hardware hardware : gpus) {
            hardware.setStatus(0);
            hardwareMapper.updateById(hardware);
        }

        mockMvc.perform(get("/api/ladder").param("category", "GPU"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows.length()").value(0));
    }

    @Test
    void pageShouldRenderForGuests() throws Exception {
        String body = mockMvc.perform(get("/ladder"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).contains("性能天梯图");
        assertThat(body).contains("性能分仅在同一类目内可比");
    }
}
