package com.zjguide.web.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 硬件列表接口。游客可访问，分页默认 12、上限 50。
 */
@SpringBootTest
@AutoConfigureMockMvc
class HardwareApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturnFirstPageWithDefaultSize() throws Exception {
        mockMvc.perform(get("/api/hardware"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(12))
                .andExpect(jsonPath("$.data.total").value(102))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(12))
                .andExpect(jsonPath("$.data.totalPages").value(9))
                .andExpect(jsonPath("$.data.brandOptions").isArray());
    }

    @Test
    void shouldFilterByCategoryAndSortByPerf() throws Exception {
        mockMvc.perform(get("/api/hardware")
                        .param("category", "CPU")
                        .param("sort", "perf_desc")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(14))
                .andExpect(jsonPath("$.data.items[0].category").value("CPU"))
                .andExpect(jsonPath("$.data.items[0].id").value(33))
                .andExpect(jsonPath("$.data.items[0].perfScore").value(97))
                .andExpect(jsonPath("$.data.items[0].price").value(4599.00))
                .andExpect(jsonPath("$.data.items[0].priceStatus").value("REFERENCE_PRICE"))
                .andExpect(jsonPath("$.data.items[0].note").value("参考价，价格可能已变动"));
    }

    @Test
    void shouldReturnReferencePriceWithNote() throws Exception {
        mockMvc.perform(get("/api/hardware").param("category", "GPU").param("sort", "price_asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(12))
                .andExpect(jsonPath("$.data.items[0].priceStatus").value("REFERENCE_PRICE"))
                .andExpect(jsonPath("$.data.items[0].note").value("参考价，价格可能已变动"))
                .andExpect(jsonPath("$.data.items[0].platform").value("JD"));
    }

    @Test
    void shouldSupportRepeatedBrandParams() throws Exception {
        mockMvc.perform(get("/api/hardware")
                        .param("category", "CPU")
                        .param("brands", "AMD", "Intel")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(14));
    }

    @Test
    void shouldReturnEmptyItemsBeyondLastPage() throws Exception {
        mockMvc.perform(get("/api/hardware").param("page", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.total").value(102));
    }

    @Test
    void shouldReturnNineCategorySummaries() throws Exception {
        mockMvc.perform(get("/api/hardware/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(9))
                .andExpect(jsonPath("$.data[0].category").value("CPU"))
                .andExpect(jsonPath("$.data[0].label").value("处理器"))
                .andExpect(jsonPath("$.data[0].onSaleCount").value(14))
                .andExpect(jsonPath("$.data[8].category").value("MONITOR"));
    }

    @Test
    void shouldReturnDetailWithParamsAndThreePlatforms() throws Exception {
        mockMvc.perform(get("/api/hardware/12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(12))
                .andExpect(jsonPath("$.data.category").value("GPU"))
                .andExpect(jsonPath("$.data.categoryLabel").value("显卡"))
                .andExpect(jsonPath("$.data.perfScore").value(60))
                .andExpect(jsonPath("$.data.params.length()").value(2))
                .andExpect(jsonPath("$.data.compatTags.length()").value(17))
                .andExpect(jsonPath("$.data.compatTags[?(@.label == '显卡长度')].value", contains("231 mm")))
                .andExpect(jsonPath("$.data.platforms.length()").value(3))
                .andExpect(jsonPath("$.data.platforms[0].platform").value("JD"))
                .andExpect(jsonPath("$.data.platforms[0].platformLabel").value("京东"))
                .andExpect(jsonPath("$.data.platforms[0].status").value("REFERENCE_PRICE"))
                .andExpect(jsonPath("$.data.platforms[1].status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.data.platforms[1].price").doesNotExist());
    }

    @Test
    void shouldReturnNotFoundForUnknownHardwareDetail() throws Exception {
        mockMvc.perform(get("/api/hardware/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void shouldRejectInvalidParams() throws Exception {
        mockMvc.perform(get("/api/hardware").param("category", "FOO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(get("/api/hardware").param("sort", "foo"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(get("/api/hardware")
                        .param("minPrice", "100")
                        .param("maxPrice", "50"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(get("/api/hardware").param("minPrice", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}
