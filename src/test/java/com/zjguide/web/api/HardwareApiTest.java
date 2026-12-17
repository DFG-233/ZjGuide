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
                .andExpect(jsonPath("$.data.total").value(28))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(12))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.brandOptions").isArray());
    }

    @Test
    void shouldFilterByCategoryAndSortByPerf() throws Exception {
        mockMvc.perform(get("/api/hardware")
                        .param("category", "CPU")
                        .param("sort", "perf_desc")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items[0].category").value("CPU"))
                .andExpect(jsonPath("$.data.items[0].perfScore").value(82))
                .andExpect(jsonPath("$.data.items[0].price").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].priceStatus").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.data.items[0].note").value("暂无报价"));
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
                .andExpect(jsonPath("$.data.total").value(4));
    }

    @Test
    void shouldReturnEmptyItemsBeyondLastPage() throws Exception {
        mockMvc.perform(get("/api/hardware").param("page", "9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.total").value(28));
    }

    @Test
    void shouldReturnNineCategorySummaries() throws Exception {
        mockMvc.perform(get("/api/hardware/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(9))
                .andExpect(jsonPath("$.data[0].category").value("CPU"))
                .andExpect(jsonPath("$.data[0].label").value("处理器"))
                .andExpect(jsonPath("$.data[0].onSaleCount").value(4))
                .andExpect(jsonPath("$.data[8].category").value("MONITOR"));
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
