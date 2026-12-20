package com.zjguide.web.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * B07 方案广场页面渲染测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
class PlazaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void plazaPageShouldRender() throws Exception {
        mockMvc.perform(get("/plaza"))
                .andExpect(status().isOk())
                .andExpect(view().name("plaza"))
                .andExpect(content().string(containsString("方案广场")))
                .andExpect(content().string(containsString("/js/plaza.js")))
                .andExpect(content().string(containsString("id=\"plazaResults\"")));
    }
}
