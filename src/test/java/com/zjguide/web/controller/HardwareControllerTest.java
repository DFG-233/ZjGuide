package com.zjguide.web.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * 硬件库页面：首页九类入口（FR-HW-01）与列表页。
 */
@SpringBootTest
@AutoConfigureMockMvc
class HardwareControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void homeShouldRenderNineCategoryEntriesWithCounts() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(model().attribute("categories", org.hamcrest.Matchers.hasSize(9)))
                .andExpect(content().string(containsString("处理器")))
                .andExpect(content().string(containsString("显示器")))
                .andExpect(content().string(containsString("款在售")))
                .andExpect(content().string(containsString("/hardware?category=CPU")));
    }

    @Test
    void hardwareListPageShouldBeReachableForGuest() throws Exception {
        mockMvc.perform(get("/hardware"))
                .andExpect(status().isOk())
                .andExpect(view().name("hardware-list"))
                .andExpect(content().string(containsString("硬件库")));
    }

    @Test
    void detailPageShouldKeepThreePlatformSlots() throws Exception {
        mockMvc.perform(get("/hardware/1"))
                .andExpect(status().isOk())
                .andExpect(view().name("hardware-detail"))
                .andExpect(content().string(containsString("处理器")))
                .andExpect(content().string(containsString("核心数")))
                .andExpect(content().string(containsString("京东")))
                .andExpect(content().string(containsString("淘宝")))
                .andExpect(content().string(containsString("拼多多")))
                .andExpect(content().string(containsString("暂无报价")));
    }

    @Test
    void unknownDetailPageShouldReturn404() throws Exception {
        mockMvc.perform(get("/hardware/999999"))
                .andExpect(status().isNotFound());
    }
}
