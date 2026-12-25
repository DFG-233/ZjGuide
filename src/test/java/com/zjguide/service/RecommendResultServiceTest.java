package com.zjguide.service;

import com.zjguide.engine.BuildCombination;
import com.zjguide.engine.CandidateFilterResult;
import com.zjguide.engine.CandidateFilterService;
import com.zjguide.engine.CandidateHardware;
import com.zjguide.engine.CombinationSearchResult;
import com.zjguide.engine.CombinationSearchService;
import com.zjguide.engine.CompatLevel;
import com.zjguide.engine.CompatResult;
import com.zjguide.engine.RecommendedBuild;
import com.zjguide.engine.Slot;
import com.zjguide.service.ai.Purpose;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildSaveCommand;
import com.zjguide.service.price.PriceStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

/**
 * R04 推荐结果服务测试。
 *
 * <p>R01/R02 用 mock 提供受控候选与组合；评分用真实 RecommendationScorer（无外部依赖），
 * 验证四维映射、取前三、模板解释、无解与保存命令。</p>
 */
@ExtendWith(MockitoExtension.class)
class RecommendResultServiceTest {

    @Mock
    private CandidateFilterService candidateFilterService;
    @Mock
    private CombinationSearchService combinationSearchService;

    private RecommendResultService service;

    @BeforeEach
    void setUp() {
        service = new RecommendResultService(candidateFilterService, combinationSearchService);
    }

    @Test
    void shouldReturnTopThreeSortedByScore() {
        AiRequirement req = requirement(10000, Purpose.GAMING);
        CandidateFilterResult filtered = filterResult();
        // 三套组合 perfScore 递增，分数应递增，返回按分数降序
        BuildCombination low = combo("low", 1000, 10, PriceStatus.FRESH);
        BuildCombination mid = combo("mid", 1000, 50, PriceStatus.FRESH);
        BuildCombination high = combo("high", 1000, 90, PriceStatus.FRESH);
        when(candidateFilterService.filter(any())).thenReturn(filtered);
        when(combinationSearchService.search(any(), anyInt()))
                .thenReturn(new CombinationSearchResult(List.of(low, mid, high), List.of()));

        List<RecommendedBuild> builds = service.recommend(req);

        assertEquals(3, builds.size());
        assertTrue(builds.get(0).score() >= builds.get(1).score());
        assertTrue(builds.get(1).score() >= builds.get(2).score());
        assertEquals("high", builds.get(0).picks().get(Slot.CPU).model());
    }

    @Test
    void shouldCapAtThreeWhenMoreCombinations() {
        AiRequirement req = requirement(10000, Purpose.GAMING);
        List<BuildCombination> combos = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            combos.add(combo("c" + i, 1000, i * 10, PriceStatus.FRESH));
        }
        when(candidateFilterService.filter(any())).thenReturn(filterResult());
        when(combinationSearchService.search(any(), anyInt()))
                .thenReturn(new CombinationSearchResult(combos, List.of()));

        List<RecommendedBuild> builds = service.recommend(req);

        assertEquals(3, builds.size());
    }

    @Test
    void shouldReturnEmptyWhenNoCombination() {
        AiRequirement req = requirement(10000, Purpose.GAMING);
        when(candidateFilterService.filter(any())).thenReturn(filterResult());
        when(combinationSearchService.search(any(), anyInt()))
                .thenReturn(new CombinationSearchResult(List.of(), List.of("预算内无组合")));

        List<RecommendedBuild> builds = service.recommend(req);

        assertTrue(builds.isEmpty());
    }

    @Test
    void explanationsShouldUseOnlyFactsFromCombination() {
        AiRequirement req = requirement(10000, Purpose.GAMING);
        BuildCombination combo = combo("事实型号X", 1000, 50, PriceStatus.REFERENCE_PRICE);
        when(candidateFilterService.filter(any())).thenReturn(filterResult());
        when(combinationSearchService.search(any(), anyInt()))
                .thenReturn(new CombinationSearchResult(List.of(combo), List.of()));

        List<RecommendedBuild> builds = service.recommend(req);

        assertEquals(1, builds.size());
        RecommendedBuild build = builds.get(0);
        String explanation = build.explanations().get(Slot.CPU);
        assertTrue(explanation.contains("事实型号X"), "解释应包含事实清单中的型号");
        assertTrue(explanation.contains("价格可能已变动"), "参考价应有提示");
        assertEquals(requiredWithGpu().size(), build.referencePriceCount());
    }

    @Test
    void priceStabilityShouldCountFreshRatio() {
        AiRequirement req = requirement(10000, Purpose.GAMING);
        // 全部 FRESH 的组合分数高于全部 REFERENCE_PRICE 的组合（其它维度相同）
        BuildCombination fresh = combo("f", 1000, 50, PriceStatus.FRESH);
        BuildCombination reference = combo("r", 1000, 50, PriceStatus.REFERENCE_PRICE);
        when(candidateFilterService.filter(any())).thenReturn(filterResult());
        when(combinationSearchService.search(any(), anyInt()))
                .thenReturn(new CombinationSearchResult(List.of(reference, fresh), List.of()));

        List<RecommendedBuild> builds = service.recommend(req);

        assertEquals(2, builds.size());
        assertEquals("f", builds.get(0).picks().get(Slot.CPU).model(),
                "全 FRESH 组合应因价格稳定性更高而排在前面");
    }

    @Test
    void toSaveCommandShouldUseAiSourceAndDraftStatus() {
        BuildCombination combo = combo("save", 1000, 50, PriceStatus.FRESH);
        RecommendedBuild build = new RecommendedBuild(combo.picks(), combo.totalPrice(),
                80.0, combo.compatResults(), Map.of(Slot.CPU, "解释"), 0);

        BuildSaveCommand command = service.toSaveCommand(build, "AI 方案");

        assertEquals("AI 方案", command.title());
        assertEquals("AI", command.source());
        assertEquals(0, command.status());
        assertEquals(requiredWithGpu().size(), command.items().size());
        BuildItemInput item = command.items().stream()
                .filter(i -> "CPU".equals(i.category())).findFirst().orElseThrow();
        assertEquals(combo.picks().get(Slot.CPU).hardwareId(), item.hardwareId());
        assertEquals(1, item.qty());
    }

    private AiRequirement requirement(int budget, Purpose purpose) {
        AiRequirement req = new AiRequirement();
        req.setBudget(budget);
        req.setPurpose(purpose);
        return req;
    }

    @Test
    void shouldRejectIncompleteCombinationForGaming() {
        AiRequirement req = requirement(10000, Purpose.GAMING);
        BuildCombination noMotherboard = without(combo("缺板", 5000, 50, PriceStatus.FRESH),
                Slot.MOTHERBOARD);
        BuildCombination noGpu = without(combo("缺卡", 5000, 50, PriceStatus.FRESH), Slot.GPU);
        when(candidateFilterService.filter(any())).thenReturn(filterResult());
        when(combinationSearchService.search(any(), anyInt()))
                .thenReturn(new CombinationSearchResult(List.of(noMotherboard, noGpu), List.of()));

        assertTrue(service.recommend(req).isEmpty(), "缺主板或游戏缺显卡不得产出推荐方案");
    }

    @Test
    void shouldAllowOfficeBuildWithoutGpu() {
        AiRequirement req = requirement(10000, Purpose.OFFICE);
        BuildCombination office = without(combo("办公", 5000, 50, PriceStatus.FRESH), Slot.GPU);
        when(candidateFilterService.filter(any())).thenReturn(filterResult());
        when(combinationSearchService.search(any(), anyInt()))
                .thenReturn(new CombinationSearchResult(List.of(office), List.of()));

        assertEquals(1, service.recommend(req).size(), "办公用途显卡非必需");
    }

    /** 候选池：CPU 两个 perfScore 10/90，其余槽位各一候选，用于分位映射。 */
    private CandidateFilterResult filterResult() {
        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        pools.put(Slot.CPU, List.of(
                new CandidateHardware(1L, Slot.CPU, "B", "low", BigDecimal.valueOf(1000),
                        PriceStatus.FRESH, 10, false),
                new CandidateHardware(2L, Slot.CPU, "B", "high", BigDecimal.valueOf(1000),
                        PriceStatus.FRESH, 90, false)));
        for (Slot slot : requiredWithGpu()) {
            if (slot != Slot.CPU) {
                pools.put(slot, List.of(new CandidateHardware(10L + slot.ordinal(), slot, "B",
                        "pool-" + slot.name(), BigDecimal.valueOf(1000), PriceStatus.FRESH, 50, false)));
            }
        }
        return new CandidateFilterResult(new EnumMap<>(Slot.class), pools, List.of());
    }

    /** 构造覆盖全部必需槽位的组合，避免兼容 BLOCK（mock 下不查硬件）。 */
    private BuildCombination combo(String model, int price, int perfScore, PriceStatus status) {
        List<Slot> slots = requiredWithGpu();
        EnumMap<Slot, CandidateHardware> picks = new EnumMap<>(Slot.class);
        BigDecimal unit = BigDecimal.valueOf(price).divide(BigDecimal.valueOf(slots.size()),
                java.math.RoundingMode.DOWN);
        long seq = (long) model.hashCode();
        for (Slot slot : slots) {
            picks.put(slot, new CandidateHardware(Math.abs(seq++) + 1000L, slot, "B",
                    slot == Slot.CPU ? model : model + "-" + slot.name(),
                    unit, status, perfScore, false));
        }
        List<CompatResult> compat = List.of(
                new CompatResult("FR-CP-01", CompatLevel.OK, "插槽匹配"));
        return new BuildCombination(picks, unit.multiply(BigDecimal.valueOf(slots.size())),
                status == PriceStatus.REFERENCE_PRICE ? slots.size() : 0, compat);
    }

    private static BuildCombination without(BuildCombination source, Slot... excluded) {
        EnumMap<Slot, CandidateHardware> picks = new EnumMap<>(source.picks());
        for (Slot slot : excluded) {
            picks.remove(slot);
        }
        return new BuildCombination(picks, source.totalPrice(),
                source.referencePriceCount(), source.compatResults());
    }

    private static List<Slot> requiredWithGpu() {
        List<Slot> slots = new ArrayList<>(RecommendResultService.REQUIRED_SLOTS);
        slots.add(Slot.GPU);
        return slots;
    }
}
