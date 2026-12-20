package com.zjguide.web.api;

import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.price.PriceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B06 改配候选接口测试：游客可用、响应结构与入参校验。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BuildSwapApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private HardwareMapper hardwareMapper;
    @Autowired
    private PriceService priceService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void isolateCatalog() {
        jdbcTemplate.update("update hardware set status = 0");
    }

    @Test
    void anonymousSwapOptionsShouldReturnDiffAndRecheckedPrice() throws Exception {
        Long base = newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "1000.00", 70);
        Long board = newHardware("MOTHERBOARD",
                "{\"socket\":\"AM5\",\"memoryType\":\"DDR5\",\"formFactor\":\"ATX\",\"m2Slots\":2}",
                "800.00", 60);
        newHardware("CPU", "{\"socket\":\"AM5\",\"tdp\":120}", "900.00", 72);

        mockMvc.perform(post("/api/build/swap-options")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(base, board)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.base.hardwareId").value(base))
                .andExpect(jsonPath("$.data.options.length()").value(greaterThan(0)))
                .andExpect(jsonPath("$.data.options[0].perfDeltaText").exists())
                .andExpect(jsonPath("$.data.options[0].priceDeltaText").exists())
                .andExpect(jsonPath("$.data.options[0].totalPrice").exists());
    }

    @Test
    void invalidTargetSlotShouldReturn400() throws Exception {
        Long cpu = newHardware("CPU", "{}", "1000.00", 70);

        mockMvc.perform(post("/api/build/swap-options")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[" + item(cpu, "CPU") + "],\"targetSlot\":\"BAD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    private Long newHardware(String category, String compatTags, String price, int perfScore) {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand("SwapApiBrand");
        hardware.setModel(category + "-" + UUID.randomUUID().toString().substring(0, 6));
        hardware.setParams("{}");
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(perfScore);
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        priceService.recordSnapshot(hardware.getId(), "JD", new BigDecimal(price),
                "测试店铺", null, LocalDateTime.now());
        return hardware.getId();
    }

    private String item(Long hardwareId, String category) {
        return "{\"hardwareId\":" + hardwareId + ",\"category\":\"" + category + "\",\"qty\":1}";
    }

    private String body(Long base, Long board) {
        return "{\"items\":[" + item(base, "CPU") + "," + item(board, "MOTHERBOARD")
                + "],\"targetSlot\":\"CPU\"}";
    }
}
