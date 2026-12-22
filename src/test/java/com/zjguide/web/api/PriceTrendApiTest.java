package com.zjguide.web.api;

import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.domain.mapper.PriceMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 历史价格趋势（P05 / FR-HW-07）：平台分组、时间窗、共享坐标、单点与空态、详情页区块。
 *
 * <p>用例自建型号与快照，不依赖种子数据的采集时点；{@code @Transactional} 回滚。
 * 型号的 {@code ref_price} 故意设成与快照无关的大值，用来证明参考价不进入曲线。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PriceTrendApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HardwareMapper hardwareMapper;

    @Autowired
    private PriceMapper priceMapper;

    @Test
    void shouldGroupByPlatformAndOrderPointsAscending() throws Exception {
        Hardware hardware = newHardware("P05-趋势-分组");
        snapshot(hardware.getId(), "JD", "2900.00", LocalDateTime.now().minusDays(20));
        snapshot(hardware.getId(), "JD", "2800.00", LocalDateTime.now().minusDays(10));
        snapshot(hardware.getId(), "JD", "2750.00", LocalDateTime.now().minusDays(1));
        snapshot(hardware.getId(), "TAOBAO", "2850.00", LocalDateTime.now().minusDays(15));

        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.days").value(30))
                .andExpect(jsonPath("$.data.hasData").value(true))
                .andExpect(jsonPath("$.data.series.length()").value(2))
                // 平台顺序固定 JD → TAOBAO；同平台内按采集时间升序
                .andExpect(jsonPath("$.data.series[0].platform").value("JD"))
                .andExpect(jsonPath("$.data.series[0].platformLabel").value("京东"))
                .andExpect(jsonPath("$.data.series[0].pointCount").value(3))
                .andExpect(jsonPath("$.data.series[0].points[0].price").value(2900.00))
                .andExpect(jsonPath("$.data.series[0].points[1].price").value(2800.00))
                .andExpect(jsonPath("$.data.series[0].points[2].price").value(2750.00))
                .andExpect(jsonPath("$.data.series[0].latestPrice").value(2750.00))
                .andExpect(jsonPath("$.data.series[0].lowestPrice").value(2750.00))
                .andExpect(jsonPath("$.data.series[0].highestPrice").value(2900.00))
                .andExpect(jsonPath("$.data.series[1].platform").value("TAOBAO"))
                .andExpect(jsonPath("$.data.series[1].pointCount").value(1))
                // 量程只来自快照，参考价 9999 不参与
                .andExpect(jsonPath("$.data.maxPrice").value(2900.00))
                .andExpect(jsonPath("$.data.minPrice").value(2750.00))
                // 共享坐标：价格越高越靠上，时间越晚越靠右
                .andExpect(jsonPath("$.data.series[0].points[0].x").value("0.0"))
                .andExpect(jsonPath("$.data.series[0].points[0].y").value("0.0"))
                .andExpect(jsonPath("$.data.series[0].points[1].y").value("66.7"))
                .andExpect(jsonPath("$.data.series[0].points[2].x").value("100.0"))
                .andExpect(jsonPath("$.data.series[0].points[2].y").value("100.0"))
                .andExpect(jsonPath("$.data.series[1].points[0].y").value("33.3"));
    }

    @Test
    void shouldFilterByDaysWindow() throws Exception {
        Hardware hardware = newHardware("P05-趋势-时间窗");
        snapshot(hardware.getId(), "JD", "2900.00", LocalDateTime.now().minusDays(20));
        snapshot(hardware.getId(), "JD", "2750.00", LocalDateTime.now().minusDays(1));
        snapshot(hardware.getId(), "TAOBAO", "2850.00", LocalDateTime.now().minusDays(15));
        snapshot(hardware.getId(), "PDD", "2700.00", LocalDateTime.now().minusDays(40));

        // 默认 30 天：40 天前的拼多多快照不出现
        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.series.length()").value(2))
                .andExpect(jsonPath("$.data.series[0].platform").value("JD"))
                .andExpect(jsonPath("$.data.series[1].platform").value("TAOBAO"));

        // 放宽到 60 天：拼多多出现，且排在最后
        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()).param("days", "60"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days").value(60))
                .andExpect(jsonPath("$.data.series.length()").value(3))
                .andExpect(jsonPath("$.data.series[2].platform").value("PDD"))
                .andExpect(jsonPath("$.data.series[2].pointCount").value(1));

        // 收紧到 7 天：只剩京东 1 条
        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()).param("days", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.series.length()").value(1))
                .andExpect(jsonPath("$.data.series[0].pointCount").value(1));
    }

    @Test
    void shouldDrawFlatLineForSingleSnapshot() throws Exception {
        Hardware hardware = newHardware("P05-趋势-单点");
        snapshot(hardware.getId(), "JD", "1999.00", LocalDateTime.now().minusDays(3));

        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.series.length()").value(1))
                .andExpect(jsonPath("$.data.series[0].pointCount").value(1))
                // 单点 + 量程为 0：纵轴居中，两端等高
                .andExpect(jsonPath("$.data.series[0].points[0].y").value("50.0"))
                .andExpect(jsonPath("$.data.series[0].polyline").value("0.0,50.0 100.0,50.0"));
    }

    @Test
    void shouldReturnEmptyTrendWhenNoSnapshot() throws Exception {
        Hardware hardware = newHardware("P05-趋势-空态");

        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasData").value(false))
                .andExpect(jsonPath("$.data.series.length()").value(0))
                .andExpect(jsonPath("$.data.minPrice").doesNotExist())
                .andExpect(jsonPath("$.data.maxPrice").doesNotExist());
    }

    @Test
    void shouldReturn404ForUnknownHardware() throws Exception {
        mockMvc.perform(get("/api/hardware/999999/price-history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void shouldRejectInvalidDays() throws Exception {
        Hardware hardware = newHardware("P05-趋势-非法参数");
        snapshot(hardware.getId(), "JD", "1000.00", LocalDateTime.now().minusDays(1));

        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()).param("days", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()).param("days", "366"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/api/hardware/{id}/price-history", hardware.getId()).param("days", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void shouldRenderTrendSectionOnDetailPage() throws Exception {
        Hardware hardware = newHardware("P05-趋势-页面");
        snapshot(hardware.getId(), "JD", "2900.00", LocalDateTime.now().minusDays(20));
        snapshot(hardware.getId(), "JD", "2750.00", LocalDateTime.now().minusDays(1));
        snapshot(hardware.getId(), "TAOBAO", "2800.00", LocalDateTime.now().minusDays(10));

        mockMvc.perform(get("/hardware/{id}", hardware.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("价格趋势")))
                .andExpect(content().string(containsString("近 30 天")))
                .andExpect(content().string(containsString("近 90 天")))
                .andExpect(content().string(containsString("京东")))
                .andExpect(content().string(containsString("<polyline")))
                .andExpect(content().string(containsString("不代表当前可成交价")));
    }

    @Test
    void shouldWarnSingleSnapshotOnDetailPage() throws Exception {
        Hardware hardware = newHardware("P05-趋势-单点页面");
        snapshot(hardware.getId(), "JD", "1999.00", LocalDateTime.now().minusDays(2));

        mockMvc.perform(get("/hardware/{id}", hardware.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("仅 1 条快照")))
                .andExpect(content().string(containsString("水平线不代表价格稳定")));
    }

    @Test
    void shouldShowEmptyStateOnDetailPage() throws Exception {
        Hardware hardware = newHardware("P05-趋势-空态页面");

        mockMvc.perform(get("/hardware/{id}", hardware.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("价格趋势")))
                .andExpect(content().string(containsString("暂无历史报价")));
    }

    @Test
    void shouldSupportNinetyDayWindowOnDetailPage() throws Exception {
        mockMvc.perform(get("/hardware/12").param("days", "90"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("价格趋势")))
                .andExpect(content().string(containsString("近 90 天")));
    }

    private Hardware newHardware(String model) {
        Hardware hardware = new Hardware();
        hardware.setCategory("GPU");
        hardware.setBrand("P05 测试品牌 " + System.nanoTime());
        hardware.setModel(model);
        hardware.setParams("{}");
        hardware.setCompatTags("{}");
        hardware.setPerfScore(50);
        // 参考价故意与快照无关：趋势曲线不得使用它
        hardware.setRefPrice(new BigDecimal("9999.00"));
        hardware.setStatus(1);
        hardwareMapper.insert(hardware);
        return hardware;
    }

    private void snapshot(Long hardwareId, String platform, String amount, LocalDateTime fetchedAt) {
        Price price = new Price();
        price.setHardwareId(hardwareId);
        price.setPlatform(platform);
        price.setPrice(new BigDecimal(amount));
        price.setShop("P05 测试店铺");
        price.setFetchedAt(fetchedAt);
        price.setExpiresAt(fetchedAt.plusHours(6));
        priceMapper.insert(price);
    }
}
