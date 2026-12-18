package com.zjguide.web.controller;

import com.zjguide.service.dto.BuildSlotView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * 攒机页渲染：九槽位与显示器「不需要」（B01）、实时总价与兼容面板（B02）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class HomeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void buildPageShouldRenderNineSlots() throws Exception {
        mockMvc.perform(get("/build"))
                .andExpect(status().isOk())
                .andExpect(view().name("build"))
                .andExpect(model().attribute("slots", hasSize(9)))
                .andExpect(content().string(containsString("模拟攒机")))
                .andExpect(content().string(containsString("处理器")))
                .andExpect(content().string(containsString("主板")))
                .andExpect(content().string(containsString("显示器")))
                .andExpect(content().string(containsString("不需要此槽位")))
                .andExpect(content().string(containsString("/js/build.js")))
                .andExpect(content().string(containsString("data-slot=\"CPU\"")))
                .andExpect(content().string(containsString("data-pick-for=\"CPU\"")))
                .andExpect(content().string(containsString("data-notneeded-for=\"MONITOR\"")))
                .andExpect(content().string(containsString("实时总价")))
                .andExpect(content().string(containsString("id=\"totalSource\"")))
                .andExpect(content().string(containsString("id=\"compatPanel\"")))
                .andExpect(content().string(containsString("id=\"compatBlock\"")))
                .andExpect(content().string(containsString("id=\"compatWarn\"")));
    }

    @Test
    void buildPageShouldExposeSlotCodesAndOnlyMonitorOptional() throws Exception {
        @SuppressWarnings("unchecked")
        List<BuildSlotView> slots = (List<BuildSlotView>) mockMvc.perform(get("/build"))
                .andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("slots");

        assertEquals(9, slots.size());
        assertEquals("CPU", slots.get(0).code());
        assertEquals("MONITOR", slots.get(8).code());
        long optionalCount = slots.stream().filter(BuildSlotView::optional).count();
        assertEquals(1, optionalCount);
        assertTrue(slots.get(8).optional());
        assertFalse(slots.get(0).optional());
    }
}
