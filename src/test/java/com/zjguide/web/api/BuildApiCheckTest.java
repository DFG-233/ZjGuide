package com.zjguide.web.api;

import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.price.PriceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B02 试算接口测试：游客可用、总价与 block/warn 响应、入参校验。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BuildApiCheckTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceService priceService;

    @Test
    void anonymousCheckShouldBeAllowedAndReturnTotalPrice() throws Exception {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\"}", "1000.00");

        mockMvc.perform(post("/api/build/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(item(cpu, "CPU", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalPrice").value(1000.00))
                .andExpect(jsonPath("$.data.complete").value(true))
                .andExpect(jsonPath("$.data.items[0].platform").value("JD"))
                .andExpect(jsonPath("$.data.hasBlock").value(false));
    }

    @Test
    void emptyItemsShouldReturnOk() throws Exception {
        mockMvc.perform(post("/api/build/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalPrice").value(0.00));
    }

    @Test
    void blockedBuildShouldReturnBlockInResult() throws Exception {
        Long cpu = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "1000.00");
        Long board = newHardware("MOTHERBOARD",
                "{\"socket\":\"LGA1700\",\"memoryType\":\"DDR4\",\"formFactor\":\"MATX\",\"m2Slots\":2}",
                "800.00");

        mockMvc.perform(post("/api/build/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(item(cpu, "CPU", 1), item(board, "MOTHERBOARD", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.hasBlock").value(true))
                .andExpect(jsonPath("$.data.blockCount").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.data.compatResults[?(@.level == 'BLOCK')]").exists());
    }

    @Test
    void invalidSlotShouldReturn400() throws Exception {
        Long cpu = newHardware("CPU", "{}", "1000.00");

        mockMvc.perform(post("/api/build/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(item(cpu, "INVALID", 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    private Long newHardware(String category, String compatTags, String price) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("ApiCheckBrand");
        hardware.setModel(category + "-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(50);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        priceService.recordSnapshot(hardware.getId(), "JD", new BigDecimal(price),
                "测试店铺", null, LocalDateTime.now());
        return hardware.getId();
    }

    private String item(Long hardwareId, String category, int qty) {
        return "{\"hardwareId\":" + hardwareId + ",\"category\":\"" + category + "\",\"qty\":" + qty + "}";
    }

    private String body(String... items) {
        return "{\"items\":[" + String.join(",", items) + "]}";
    }
}
