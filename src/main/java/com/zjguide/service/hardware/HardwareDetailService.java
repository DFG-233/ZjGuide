package com.zjguide.service.hardware;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.hardware.dto.HardwareDetail;
import com.zjguide.service.hardware.dto.PlatformPriceRow;
import com.zjguide.service.hardware.dto.SpecRow;
import com.zjguide.service.price.PriceService;
import com.zjguide.service.price.dto.HardwarePriceView;
import com.zjguide.service.price.dto.PlatformPriceView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 硬件详情（H04）：参数表、兼容标签、三平台报价展示。
 *
 * <p>价格与时效一律复用 P01 的 {@link PriceService#viewPrices}，本类只补展示文案；
 * 兼容标签只展示，不在这里做判定（判定归丙的兼容引擎）。</p>
 *
 * <p>口径来源：FR-HW-04、FR-HW-05 与《H04-详情页-计划书》第 3 节。</p>
 */
@Service
public class HardwareDetailService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String UNKNOWN = "未知";
    private static final Map<String, String> PLATFORM_LABELS = Map.of(
            "JD", "京东",
            "TAOBAO", "淘宝",
            "PDD", "拼多多");

    private final HardwareMapper hardwareMapper;
    private final PriceService priceService;

    public HardwareDetailService(HardwareMapper hardwareMapper, PriceService priceService) {
        this.hardwareMapper = hardwareMapper;
        this.priceService = priceService;
    }

    /**
     * 读取型号详情。下架型号照常返回（页面标「已下架」），不存在才 404。
     *
     * @throws BusinessException 型号不存在时抛 {@code NOT_FOUND}
     */
    @Transactional(readOnly = true)
    public HardwareDetail detail(Long hardwareId) {
        Hardware hardware = hardwareId == null ? null : hardwareMapper.selectById(hardwareId);
        if (hardware == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在");
        }

        HardwarePriceView prices = priceService.viewPrices(hardwareId);
        LocalDateTime now = LocalDateTime.now();

        return new HardwareDetail(
                hardware.getId(),
                hardware.getCategory(),
                HardwareCategory.of(hardware.getCategory())
                        .map(HardwareCategory::label)
                        .orElse(hardware.getCategory()),
                hardware.getBrand(),
                hardware.getModel(),
                hardware.getPerfScore(),
                hardware.getRefPrice(),
                hardware.getStatus(),
                buildRows(hardware.getParams(), HardwareFieldDictionary.paramLabels(hardware.getCategory())),
                buildRows(hardware.getCompatTags(), HardwareFieldDictionary.compatLabels()),
                toPlatformRows(prices, now),
                prices.lowestPrice(),
                prices.lowestPlatform(),
                prices.lowestStatus());
    }

    /**
     * 按字典顺序生成展示行。
     *
     * <p>字典里有但 JSON 缺的键显示「未知」；JSON 里有但字典没有的键追加在末尾，标签用原键名，
     * 避免新采字段被静默吞掉。</p>
     */
    private List<SpecRow> buildRows(String rawJson, Map<String, String> labels) {
        Map<String, JsonNode> values = parseObject(rawJson);
        List<SpecRow> rows = new ArrayList<>(labels.size() + values.size());

        for (Map.Entry<String, String> entry : labels.entrySet()) {
            rows.add(new SpecRow(entry.getValue(), formatValue(values.get(entry.getKey()), entry.getKey())));
        }
        for (Map.Entry<String, JsonNode> entry : values.entrySet()) {
            if (!labels.containsKey(entry.getKey())) {
                rows.add(new SpecRow(entry.getKey(), formatValue(entry.getValue(), entry.getKey())));
            }
        }
        return List.copyOf(rows);
    }

    private Map<String, JsonNode> parseObject(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return Map.of();
        }
        JsonNode node;
        try {
            node = MAPPER.readTree(rawJson);
        } catch (Exception ex) {
            return Map.of();
        }
        if (node == null || !node.isObject()) {
            return Map.of();
        }
        Map<String, JsonNode> values = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            values.put(field.getKey(), field.getValue());
        }
        return values;
    }

    private String formatValue(JsonNode node, String key) {
        if (node == null || node.isNull()) {
            return UNKNOWN;
        }
        if (node.isArray()) {
            if (node.isEmpty()) {
                return UNKNOWN;
            }
            List<String> parts = new ArrayList<>(node.size());
            for (JsonNode element : node) {
                parts.add(element.asText());
            }
            return String.join("、", parts);
        }
        if (node.isObject()) {
            return node.toString();
        }
        String text = node.asText();
        if (text.isBlank()) {
            return UNKNOWN;
        }
        String unit = HardwareFieldDictionary.unitOf(key);
        return unit == null ? text : text + " " + unit;
    }

    private List<PlatformPriceRow> toPlatformRows(HardwarePriceView prices, LocalDateTime now) {
        List<PlatformPriceRow> rows = new ArrayList<>(prices.platforms().size());
        for (PlatformPriceView platform : prices.platforms()) {
            rows.add(new PlatformPriceRow(
                    platform.platform(),
                    PLATFORM_LABELS.getOrDefault(platform.platform(), platform.platform()),
                    platform.status(),
                    platform.price(),
                    platform.shop(),
                    platform.url(),
                    relativeFetchedAt(platform.fetchedAt(), now),
                    platform.note()));
        }
        return List.copyOf(rows);
    }

    /**
     * 「X 小时前采集」文案。页面与 JSON 出口共用，保证同一数据只有一种说法。
     */
    private String relativeFetchedAt(LocalDateTime fetchedAt, LocalDateTime now) {
        if (fetchedAt == null) {
            return null;
        }
        Duration elapsed = Duration.between(fetchedAt, now);
        if (elapsed.isNegative() || elapsed.toMinutes() < 1) {
            return "刚刚采集";
        }
        if (elapsed.toMinutes() < 60) {
            return elapsed.toMinutes() + " 分钟前采集";
        }
        if (elapsed.toHours() < 24) {
            return elapsed.toHours() + " 小时前采集";
        }
        return elapsed.toDays() + " 天前采集";
    }
}
