package com.zjguide.engine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.ai.Purpose;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.price.PriceStatus;
import com.zjguide.engine.PricingService.PricedItem;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * R01 候选筛选与预算分配。
 *
 * <p>职责边界：本类只把需求收敛成「每槽位预算 + 每槽位候选池」，供 R02 在同一候选池内做
 * 组合搜索与兼容过滤。本类不做兼容判断、不枚举组合、不打分，也不另写计价口径；
 * 单价统一通过 {@link com.zjguide.engine.PricingService} 获取。</p>
 */
@Service
public class CandidateFilterService {

    /** 每个槽位最多保留的候选数，后续由 R02 继续收敛到 500 组以内。 */
    public static final int MAX_CANDIDATES_PER_SLOT = 5;

    private static final BigDecimal MONITOR_SHARE = new BigDecimal("0.12");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final List<Slot> CORE_SLOTS = List.of(
            Slot.CPU, Slot.MOTHERBOARD, Slot.RAM, Slot.GPU,
            Slot.SSD, Slot.PSU, Slot.CASE, Slot.COOLER);
    private static final List<Slot> ALL_SLOTS = List.of(
            Slot.CPU, Slot.MOTHERBOARD, Slot.RAM, Slot.GPU,
            Slot.SSD, Slot.PSU, Slot.CASE, Slot.COOLER, Slot.MONITOR);

    private static final Map<Purpose, Map<Slot, BigDecimal>> CORE_WEIGHTS = Map.of(
            Purpose.GENERAL, weights("0.18", "0.11", "0.09", "0.24", "0.12", "0.10", "0.07", "0.09"),
            Purpose.OFFICE, weights("0.20", "0.12", "0.12", "0.12", "0.16", "0.09", "0.08", "0.11"),
            Purpose.GAMING, weights("0.16", "0.10", "0.08", "0.32", "0.12", "0.11", "0.06", "0.05"),
            Purpose.EDITING, weights("0.22", "0.11", "0.16", "0.24", "0.16", "0.06", "0.02", "0.03"));

    private static final Comparator<CandidateHardware> CANDIDATE_ORDER = Comparator
            .comparing(CandidateHardware::brandMatched, Comparator.reverseOrder())
            .thenComparing(CandidateHardware::perfScore, Comparator.nullsLast(Comparator.<Integer>reverseOrder()))
            .thenComparing(CandidateHardware::price)
            .thenComparing(CandidateHardware::hardwareId);

    private final HardwareMapper hardwareMapper;
    private final PricingService pricingService;

    public CandidateFilterService(HardwareMapper hardwareMapper, PricingService pricingService) {
        this.hardwareMapper = hardwareMapper;
        this.pricingService = pricingService;
    }

    /**
     * 按结构化需求生成预算分配与各槽位候选池。
     *
     * @param requirement A01/A02 产出的完整需求
     * @return 预算、候选与提示；不会修改传入需求
     */
    public CandidateFilterResult filter(AiRequirement requirement) {
        validate(requirement);

        boolean withMonitor = !Boolean.FALSE.equals(requirement.getWithMonitor());
        List<Slot> slots = withMonitor ? ALL_SLOTS : CORE_SLOTS;
        Map<Slot, BigDecimal> budgets = allocateBudgets(
                requirement.getBudget(), requirement.getPurpose(), withMonitor);
        Map<Slot, List<CandidateHardware>> candidates = new EnumMap<>(Slot.class);
        List<String> notes = new ArrayList<>();

        List<Hardware> hardware = hardwareMapper.selectList(new LambdaQueryWrapper<Hardware>()
                .eq(Hardware::getStatus, 1)
                .in(Hardware::getCategory, slots.stream().map(Slot::name).toList()));
        if (hardware == null || hardware.isEmpty()) {
            slots.forEach(slot -> candidates.put(slot, List.of()));
            notes.add("在售硬件为空，未生成候选");
            return result(budgets, candidates, notes);
        }

        Map<Long, PricedItem> pricedById = pricingService.priceOfBatch(
                        hardware.stream().map(Hardware::getId).toList()).stream()
                .collect(Collectors.toMap(PricedItem::hardwareId, Function.identity(),
                        (a, b) -> a, LinkedHashMap::new));

        Set<String> brandTokens = parseBrands(requirement.getBrandPreference());
        int requiredResolution = resolutionRank(requirement.getResolution());

        for (Slot slot : slots) {
            BigDecimal slotBudget = budgets.get(slot);
            if (slotBudget.signum() == 0) {
                candidates.put(slot, List.of());
                notes.add(slot.getLabel() + "：预算为 0，未生成候选");
                continue;
            }

            List<Hardware> inSlot = hardware.stream()
                    .filter(item -> slot.name().equals(item.getCategory()))
                    .toList();
            boolean brandHasMatch = brandTokens.isEmpty() || inSlot.stream()
                    .anyMatch(item -> matchesBrand(item, brandTokens));
            if (!brandTokens.isEmpty() && !brandHasMatch) {
                notes.add(slot.getLabel() + "：品牌偏好未匹配，已放宽");
            }

            List<CandidateHardware> pool = new ArrayList<>();
            for (Hardware item : inSlot) {
                PricedItem priced = pricedById.get(item.getId());
                if (priced == null || priced.unitPrice() == null || priced.status() == PriceStatus.UNAVAILABLE) {
                    continue;
                }
                if (priced.unitPrice().compareTo(slotBudget) > 0) {
                    continue;
                }
                if (slot == Slot.MONITOR && requiredResolution > 0
                        && !monitorMeets(item, requiredResolution)) {
                    continue;
                }
                boolean brandMatched = matchesBrand(item, brandTokens);
                if (!brandTokens.isEmpty() && brandHasMatch && !brandMatched) {
                    continue;
                }
                pool.add(new CandidateHardware(item.getId(), slot, item.getBrand(), item.getModel(),
                        priced.unitPrice(), priced.status(), item.getPerfScore(), brandMatched));
            }

            pool.sort(CANDIDATE_ORDER);
            int limit = Math.min(MAX_CANDIDATES_PER_SLOT, pool.size());
            candidates.put(slot, List.copyOf(pool.subList(0, limit)));
            if (limit == 0) {
                notes.add(slot.getLabel() + "：预算内没有可用候选");
            }
        }
        return result(budgets, candidates, notes);
    }

    private static CandidateFilterResult result(Map<Slot, BigDecimal> budgets,
                                                Map<Slot, List<CandidateHardware>> candidates,
                                                List<String> notes) {
        return new CandidateFilterResult(
                Collections.unmodifiableMap(budgets),
                Collections.unmodifiableMap(candidates),
                List.copyOf(notes));
    }

    private void validate(AiRequirement requirement) {
        if (requirement == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "需求不能为空");
        }
        if (!requirement.isComplete()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "需求信息不完整");
        }
        if (requirement.getBudget() == null || requirement.getBudget() <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "预算必须大于 0");
        }
        if (requirement.getPurpose() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用途不能为空");
        }
    }

    private Map<Slot, BigDecimal> allocateBudgets(Integer budgetValue, Purpose purpose, boolean withMonitor) {
        BigDecimal total = BigDecimal.valueOf(budgetValue);
        BigDecimal coreTotal = withMonitor
                ? total.multiply(BigDecimal.ONE.subtract(MONITOR_SHARE))
                : total;

        Map<Slot, BigDecimal> weights = CORE_WEIGHTS.getOrDefault(purpose, CORE_WEIGHTS.get(Purpose.GENERAL));
        Map<Slot, BigDecimal> exact = new EnumMap<>(Slot.class);
        for (Slot slot : CORE_SLOTS) {
            exact.put(slot, coreTotal.multiply(weights.get(slot)));
        }
        if (withMonitor) {
            exact.put(Slot.MONITOR, total.multiply(MONITOR_SHARE));
        }

        List<Slot> slots = withMonitor ? ALL_SLOTS : CORE_SLOTS;
        Map<Slot, BigDecimal> result = new EnumMap<>(Slot.class);
        BigDecimal assigned = BigDecimal.ZERO;
        for (Slot slot : slots) {
            BigDecimal whole = exact.get(slot).setScale(0, RoundingMode.DOWN);
            result.put(slot, whole);
            assigned = assigned.add(whole);
        }

        long remainder = total.subtract(assigned).longValueExact();
        if (remainder > 0) {
            List<Slot> byFraction = new ArrayList<>(slots);
            byFraction.sort((left, right) -> {
                int byValue = fractional(exact.get(right)).compareTo(fractional(exact.get(left)));
                return byValue != 0
                        ? byValue
                        : Integer.compare(ALL_SLOTS.indexOf(left), ALL_SLOTS.indexOf(right));
            });
            for (int i = 0; i < remainder; i++) {
                Slot slot = byFraction.get(i % byFraction.size());
                result.put(slot, result.get(slot).add(BigDecimal.ONE));
            }
        }
        return result;
    }

    private static BigDecimal fractional(BigDecimal value) {
        return value.subtract(value.setScale(0, RoundingMode.DOWN));
    }

    private static Set<String> parseBrands(String preference) {
        if (preference == null || preference.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(preference.split("[,，、\\s]+"))
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .filter(value -> !value.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private boolean matchesBrand(Hardware hardware, Set<String> tokens) {
        if (tokens.isEmpty() || hardware.getBrand() == null) {
            return false;
        }
        String brand = hardware.getBrand().toLowerCase(Locale.ROOT);
        return tokens.stream().anyMatch(brand::contains);
    }

    private static int resolutionRank(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if ("FHD".equals(value)) {
            value = "1080P";
        }
        return switch (value) {
            case "1080P" -> 1;
            case "2K" -> 2;
            case "4K" -> 3;
            default -> 0;
        };
    }

    private boolean monitorMeets(Hardware hardware, int requiredRank) {
        return resolutionRank(readCompatString(hardware, "resolution")) >= requiredRank;
    }

    private String readCompatString(Hardware hardware, String key) {
        String compatTags = hardware.getCompatTags();
        if (compatTags == null || compatTags.isBlank()) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(compatTags);
            if (node == null || !node.isObject()) {
                return null;
            }
            JsonNode value = node.get(key);
            if (value == null || value.isNull()) {
                return null;
            }
            String text = value.asText().trim();
            return text.isEmpty() ? null : text;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private static Map<Slot, BigDecimal> weights(String cpu, String motherboard, String ram, String gpu,
                                                 String ssd, String psu, String pcCase, String cooler) {
        Map<Slot, BigDecimal> map = new EnumMap<>(Slot.class);
        map.put(Slot.CPU, new BigDecimal(cpu));
        map.put(Slot.MOTHERBOARD, new BigDecimal(motherboard));
        map.put(Slot.RAM, new BigDecimal(ram));
        map.put(Slot.GPU, new BigDecimal(gpu));
        map.put(Slot.SSD, new BigDecimal(ssd));
        map.put(Slot.PSU, new BigDecimal(psu));
        map.put(Slot.CASE, new BigDecimal(pcCase));
        map.put(Slot.COOLER, new BigDecimal(cooler));
        return map;
    }
}
