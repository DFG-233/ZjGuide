package com.zjguide.web;

import com.zjguide.domain.entity.Build;
import com.zjguide.domain.mapper.BuildMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 平台预置方案浏览页与只读接口（B05）：游客可访问、20 套、九槽位、404 边界。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PresetPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BuildMapper buildMapper;

    @Test
    void guestShouldSeeTwentyPresets() throws Exception {
        mockMvc.perform(get("/presets"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("平台预置方案")))
                .andExpect(content().string(containsString("data-preset-count=\"20\"")))
                .andExpect(content().string(containsString("入门办公")))
                .andExpect(content().string(containsString("旗舰全能")));
    }

    @Test
    void presetListApiShouldReturnTwentyOrderedByPrice() throws Exception {
        mockMvc.perform(get("/api/presets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(20))
                .andExpect(jsonPath("$.data[0].id").value(101))
                .andExpect(jsonPath("$.data[19].id").value(116));
    }

    @Test
    void guestShouldOpenPresetDetail() throws Exception {
        mockMvc.perform(get("/presets/101"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("入门办公")))
                .andExpect(content().string(containsString("参考价合计")))
                .andExpect(content().string(containsString("兼容自检：11 条规则全部通过")))
                .andExpect(content().string(containsString("PRESET-01-OFFICE")));
    }

    @Test
    void presetDetailApiShouldExposeNineItemsAndNoBlock() throws Exception {
        mockMvc.perform(get("/api/presets/101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.source").value("PRESET"))
                .andExpect(jsonPath("$.data.items.length()").value(9))
                .andExpect(jsonPath("$.data.compatResults.length()").value(11))
                .andExpect(jsonPath("$.data.compatResults[?(@.level=='BLOCK')]").isEmpty());
    }

    @Test
    void missingPresetShouldReturn404() throws Exception {
        mockMvc.perform(get("/presets/99999"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/presets/99999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void normalBuildShouldNotBeReachableAsPreset() throws Exception {
        Build build = new Build();
        build.setUserId(1L);
        build.setTitle("普通用户方案");
        build.setSource("MANUAL");
        build.setStatus(1);
        build.setTotalPrice(new BigDecimal("100.00"));
        build.setShareCode(Build.newShareCode());
        buildMapper.insert(build);

        mockMvc.perform(get("/presets/" + build.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/presets/" + build.getId()))
                .andExpect(status().isNotFound());
    }
}
