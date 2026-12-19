package com.zjguide.web.api;

import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 硬件关键字搜索集成测试（H03，FR-HW-02）：命中型号 / 品牌 / 别名，归一化与筛选组合。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HardwareSearchApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HardwareMapper hardwareMapper;

    @Test
    void keywordShouldHitWholeSeries() throws Exception {
        // 5060 命中 V3 的战斧/魔刃，以及 V6 的 5060 Ti 16GB、DUAL 5060、万图师 5060 Ti
        mockMvc.perform(get("/api/hardware").param("keyword", "5060").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.items[*].id").value(hasItems(12, 13, 58, 59, 69)));
    }

    @Test
    void keywordShouldHitAliasOnly() throws Exception {
        // 「七彩虹战斧5060Ti」只出现在型号 58 的别名里
        mockMvc.perform(get("/api/hardware").param("keyword", "七彩虹战斧5060Ti").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(58));
    }

    @Test
    void keywordShouldBeNormalized() throws Exception {
        // 连字符归一：RTX-5060 等价于 5060
        mockMvc.perform(get("/api/hardware").param("keyword", "RTX-5060").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5));

        // 全角字母 + 全角空格：ＲＴＸ　５０６０ 等价于 5060
        mockMvc.perform(get("/api/hardware").param("keyword", "ＲＴＸ　５０６０").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5));

        // 品牌忽略大小写
        mockMvc.perform(get("/api/hardware").param("keyword", "colorful").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5));
    }

    @Test
    void keywordShouldCombineWithFilters() throws Exception {
        mockMvc.perform(get("/api/hardware").param("keyword", "5060")
                        .param("category", "GPU").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5));

        mockMvc.perform(get("/api/hardware").param("keyword", "5060")
                        .param("category", "CPU").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void unknownKeywordShouldReturnEmpty() throws Exception {
        mockMvc.perform(get("/api/hardware").param("keyword", "不存在的型号xyz").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void offSaleHardwareShouldNotBeSearched() throws Exception {
        Hardware hardware = hardwareMapper.selectById(12L);
        hardware.setStatus(0);
        hardwareMapper.updateById(hardware);

        mockMvc.perform(get("/api/hardware").param("keyword", "5060").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items[?(@.id==12)]").isEmpty());
    }

    @Test
    void blankKeywordShouldReturnAllOnSale() throws Exception {
        mockMvc.perform(get("/api/hardware").param("keyword", "  ").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(102));
    }
}
