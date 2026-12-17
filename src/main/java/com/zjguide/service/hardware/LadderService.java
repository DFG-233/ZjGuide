package com.zjguide.service.hardware;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.engine.PricingService;
import com.zjguide.service.hardware.dto.LadderParam;
import com.zjguide.service.hardware.dto.LadderRow;
import com.zjguide.service.hardware.dto.LadderView;
import com.zjguide.service.price.PriceStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 性能天梯图（P04，FR-LD-01 / FR-LD-02）。
 *
 * <p>只列在售型号，按类目内性能分降序；价格走 {@link PricingService#priceOfBatch}，与列表 / 详情同源。
 * 分档只影响配色，不改变排序；性能分为空的型号沉底并标「未评分」。</p>
 *
 * <p>可比性声明（FR-LD-03）由页面负责展示，接口不合并跨类目数据。</p>
 */
@Service
public class LadderService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int STATUS_ON_SALE = 1;

    private static final int TIER_ONE_SCORE = 80;
    private static final int TIER_TWO_SCORE = 60;
    private static final int TIER_THREE_SCORE = 40;

    private final HardwareMapper hardwareMapper;
    private final PricingService pricingService;

    public LadderService(HardwareMapper hardwareMapper, PricingService pricingService) {
        this.hardwareMapper = hardwareMapper;
        this.pricingService = pricingService;
    }

    /**
     * 类目天梯：在售型号按性能分降序，空值沉底，再按 ID 升序保证稳定。
     *
     * @throws BusinessException 类目为空或未知时抛 {@code BAD_REQUEST}
     */
    @Transactional(readOnly = true)
    public LadderView ladder(String category) {
        HardwareCategory target = HardwareCategory.of(category)
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST,
                        category == null || category.isBlank()
                                ? "请选择类目" : "未知的硬件类目：" + category));

        List<Hardware> hardwares = new ArrayList<>(hardwareMapper.selectList(
                new LambdaQueryWrapper<Hardware>()
                        .eq(Hardware::getCategory, target.code())
                        .eq(Hardware::getStatus, STATUS_ON_SALE)));
        hardwares.sort(Comparator
                .<Hardware, Integer>comparing(Hardware::getPerfScore,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Hardware::getId));

        Map<Long, PricingService.PricedItem> priceById = new LinkedHashMap<>();
        if (!hardwares.isEmpty()) {
            for (PricingService.PricedItem priced : pricingService.priceOfBatch(
                    hardwares.stream().map(Hardware::getId).toList())) {
                priceById.put(priced.hardwareId(), priced);
            }
        }

        List<LadderRow> rows = hardwares.stream()
                .map(hardware -> toRow(hardware, priceById.get(hardware.getId())))
                .toList();
        return new LadderView(target.code(), target.label(), rows);
    }

    private LadderRow toRow(Hardware hardware, PricingService.PricedItem priced) {
        BigDecimal price = priced == null ? null : priced.unitPrice();
        String platform = priced == null ? null : priced.platform();
        PriceStatus status = priced == null || priced.status() == null
                ? PriceStatus.UNAVAILABLE
                : priced.status();
        int tier = tierOf(hardware.getPerfScore());
        return new LadderRow(
                hardware.getId(),
                hardware.getBrand(),
                hardware.getModel(),
                hardware.getPerfScore(),
                tier,
                tierLabel(tier),
                price,
                platform,
                status,
                keyParams(hardware));
    }

    /** 固定分数带：≥80 / 60–79 / 40–59 / <40；空值单独一档。 */
    private int tierOf(Integer perfScore) {
        if (perfScore == null) {
            return 0;
        }
        if (perfScore >= TIER_ONE_SCORE) {
            return 1;
        }
        if (perfScore >= TIER_TWO_SCORE) {
            return 2;
        }
        return perfScore >= TIER_THREE_SCORE ? 3 : 4;
    }

    private String tierLabel(int tier) {
        return switch (tier) {
            case 1 -> "第一档";
            case 2 -> "第二档";
            case 3 -> "第三档";
            case 4 -> "第四档";
            default -> "未评分";
        };
    }

    /** 按字段字典顺序取关键参数；缺失或空白的键不出现（详情页仍会显示「未知」）。 */
    private List<LadderParam> keyParams(Hardware hardware) {
        Map<String, JsonNode> values = parseParams(hardware.getParams());
        if (values.isEmpty()) {
            return List.of();
        }
        List<LadderParam> params = new ArrayList<>();
        for (Map.Entry<String, String> entry
                : HardwareFieldDictionary.paramLabels(hardware.getCategory()).entrySet()) {
            String value = formatValue(values.get(entry.getKey()), entry.getKey());
            if (value != null) {
                params.add(new LadderParam(entry.getValue(), value));
            }
        }
        return List.copyOf(params);
    }

    private Map<String, JsonNode> parseParams(String rawJson) {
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
            return null;
        }
        String text;
        if (node.isArray()) {
            if (node.isEmpty()) {
                return null;
            }
            List<String> parts = new ArrayList<>(node.size());
            for (JsonNode element : node) {
                parts.add(element.asText());
            }
            text = String.join("、", parts);
        } else if (node.isObject()) {
            text = node.toString();
        } else {
            text = node.asText();
        }
        if (text.isBlank()) {
            return null;
        }
        String unit = HardwareFieldDictionary.unitOf(key);
        return unit == null ? text : text + " " + unit;
    }
}
