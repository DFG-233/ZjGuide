package com.zjguide.web.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 报价查询接口。游客可访问（不在登录拦截范围内），三个平台槽位固定返回。
 */
@SpringBootTest
@AutoConfigureMockMvc
class PriceApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturnThreePlatformSlotsForKnownHardware() throws Exception {
        // V3 样本 id=12：七彩虹 RTX 5060，有京东报价与参考价
        mockMvc.perform(get("/api/hardware/12/prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.hardwareId").value(12))
                .andExpect(jsonPath("$.data.platforms.length()").value(3))
                .andExpect(jsonPath("$.data.platforms[0].platform").value("JD"))
                .andExpect(jsonPath("$.data.platforms[1].platform").value("TAOBAO"))
                .andExpect(jsonPath("$.data.platforms[2].platform").value("PDD"));
    }

    @Test
    void shouldReturnNotFoundForUnknownHardware() throws Exception {
        mockMvc.perform(get("/api/hardware/999999/prices"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void shouldReturnBatchPricesAndSkipUnknownIds() throws Exception {
        mockMvc.perform(get("/api/hardware/prices").param("ids", "12,13,999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].platforms.length()").value(3))
                .andExpect(jsonPath("$.data[0].category").exists());
    }

    @Test
    void shouldReturnEmptyListWhenIdsMissing() throws Exception {
        mockMvc.perform(get("/api/hardware/prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }
}
