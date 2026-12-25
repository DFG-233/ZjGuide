package com.zjguide.service;

import com.zjguide.engine.BuildCombination;
import com.zjguide.engine.CandidateFilterResult;
import com.zjguide.engine.CandidateFilterService;
import com.zjguide.engine.CandidateHardware;
import com.zjguide.engine.CombinationSearchResult;
import com.zjguide.engine.CombinationSearchService;
import com.zjguide.engine.RecommendationScoreInput;
import com.zjguide.engine.RecommendationScoreResult;
import com.zjguide.engine.RecommendationScorer;
import com.zjguide.engine.RecommendedBuild;
import com.zjguide.engine.Slot;
import com.zjguide.service.ai.Purpose;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildSaveCommand;
import com.zjguide.service.price.PriceStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * R04 三套结果与落地。
 *
 * <p>把 R01（候选池）→ R02（≤500 组合）→ R03（评分骨架）串起来：对组合按四维映射打分，
 * 取综合分前三套，生成逐件模板解释。只产出可读结果，不访问模型（解释接地归 A04）、
 * 不写库（落地由调用方用 {@link #toSaveCommand} 交 B03 完成）。</p>
 */
@Service
public class RecommendResultService {

    /** 最多返回三套。 */
    public static final int TOP_N = 3;

    /**
     * 装机必需槽位：缺任一项就不能作为可装机方案输出。
     * 显示器可按需求「不需要」，显卡仅对游戏/剪辑等用途必需。
     */
    public static final List<Slot> REQUIRED_SLOTS = List.of(
            Slot.CPU, Slot.MOTHERBOARD, Slot.RAM, Slot.SSD,
            Slot.PSU, Slot.CASE, Slot.COOLER);

    private final CandidateFilterService candidateFilterService;
    private final CombinationSearchService combinationSearchService;
    private final RecommendationScorer scorer = new RecommendationScorer();

    public RecommendResultService(CandidateFilterService candidateFilterService,
                                  CombinationSearchService combinationSearchService) {
        this.candidateFilterService = candidateFilterService;
        this.combinationSearchService = combinationSearchService;
    }

    /**
     * 生成推荐方案（最多三套，可能为空）。
     *
     * @param requirement 完整结构化需求（R01 会再次校验）
     * @return 按综合分降序的推荐方案；无解返回空列表
     */
    public List<RecommendedBuild> recommend(AiRequirement requirement) {
        CandidateFilterResult filtered = candidateFilterService.filter(requirement);
        CombinationSearchResult searched = combinationSearchService.search(
                filtered, requirement.getBudget());

        if (searched.combinations().isEmpty()) {
            return List.of();
        }

        // 必需槽位完整性护栏：R01 候选池为空时 R02 会跳过该槽位，
        // 不能把缺主板/缺显卡的残件组合当成可装机方案打分输出。
        List<Slot> required = requiredSlots(requirement);
        List<BuildCombination> complete = searched.combinations().stream()
                .filter(combo -> combo != null && combo.picks() != null
                        && combo.picks().keySet().containsAll(required))
                .toList();
        if (complete.isEmpty()) {
            return List.of();
        }

        List<ScoredCombination> scored = new ArrayList<>(complete.size());
        for (int i = 0; i < complete.size(); i++) {
            BuildCombination combo = complete.get(i);
            double totalScore = scoreCombination(combo, filtered).totalScore();
            scored.add(new ScoredCombination(combo, totalScore, i));
        }

        scored.sort(Comparator
                .comparingDouble(ScoredCombination::score).reversed()
                .thenComparing(s -> s.combination().totalPrice())
                .thenComparingInt(ScoredCombination::order));

        int limit = Math.min(TOP_N, scored.size());
        List<RecommendedBuild> result = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            ScoredCombination item = scored.get(i);
            result.add(toRecommendedBuild(item.combination(), item.score()));
        }
        return List.copyOf(result);
    }

    /** 按用途确定本次推荐必须覆盖的槽位。 */
    private static List<Slot> requiredSlots(AiRequirement requirement) {
        Purpose purpose = requirement == null ? null : requirement.getPurpose();
        if (purpose == Purpose.GAMING || purpose == Purpose.EDITING) {
            List<Slot> withGpu = new ArrayList<>(REQUIRED_SLOTS);
            withGpu.add(Slot.GPU);
            return List.copyOf(withGpu);
        }
        return REQUIRED_SLOTS;
    }

    /** 把一套推荐方案转成 B03 保存命令（source=AI、status=0 草稿）。 */
    public BuildSaveCommand toSaveCommand(RecommendedBuild build, String title) {
        List<BuildItemInput> items = new ArrayList<>(build.picks().size());
        for (Map.Entry<Slot, CandidateHardware> entry : build.picks().entrySet()) {
            items.add(new BuildItemInput(entry.getValue().hardwareId(),
                    entry.getKey().name(), 1));
        }
        return new BuildSaveCommand(title, "AI", 0, items);
    }

    /** 对单个组合算综合分：四维映射交给 R03 骨架合成，热度缺失由骨架重新归一化。 */
    private RecommendationScoreResult scoreCombination(BuildCombination combo,
                                                       CandidateFilterResult filtered) {
        double performance = averagePercentile(combo, filtered, false);
        double value = averagePercentile(combo, filtered, true);
        double stability = priceStability(combo);
        return scorer.score(new RecommendationScoreInput(
                performance, value, null, stability));
    }

    /**
     * 逐件 perfScore 在该槽位候选池内的分位均值（0~100）。
     *
     * @param valueWeighted true 时按 1/price 加权，得到性价比代理分
     */
    private double averagePercentile(BuildCombination combo, CandidateFilterResult filtered,
                                     boolean valueWeighted) {
        double weightedSum = 0.0;
        double weightTotal = 0.0;
        int counted = 0;
        for (Map.Entry<Slot, CandidateHardware> entry : combo.picks().entrySet()) {
            Slot slot = entry.getKey();
            CandidateHardware pick = entry.getValue();
            if (pick.perfScore() == null) {
                continue;
            }
            double percentile = percentileInPool(slot, pick, filtered);
            if (valueWeighted) {
                double price = pick.price() == null || pick.price().signum() <= 0
                        ? 1.0 : pick.price().doubleValue();
                double w = 1.0 / price;
                weightedSum += percentile * w;
                weightTotal += w;
            } else {
                weightedSum += percentile;
            }
            counted++;
        }
        if (counted == 0) {
            return 0.0;
        }
        if (valueWeighted) {
            return weightTotal > 0 ? clamp(weightedSum / weightTotal) : 0.0;
        }
        return clamp(weightedSum / counted);
    }

    /** perfScore 在槽位候选池内的线性分位：最小 0、最大 100；池内唯一记 100。 */
    private double percentileInPool(Slot slot, CandidateHardware pick, CandidateFilterResult filtered) {
        List<CandidateHardware> pool = filtered.candidates().get(slot);
        if (pool == null || pool.isEmpty()) {
            return 100.0;
        }
        List<Integer> scores = new ArrayList<>();
        for (CandidateHardware candidate : pool) {
            if (candidate.perfScore() != null) {
                scores.add(candidate.perfScore());
            }
        }
        if (scores.isEmpty()) {
            return 100.0;
        }
        int min = scores.stream().mapToInt(Integer::intValue).min().orElseThrow();
        int max = scores.stream().mapToInt(Integer::intValue).max().orElseThrow();
        if (max == min) {
            return 100.0;
        }
        return clamp((pick.perfScore() - min) * 100.0 / (max - min));
    }

    /** 价格稳定性代理：FRESH 件数 / 总件数 × 100。 */
    private double priceStability(BuildCombination combo) {
        if (combo.picks().isEmpty()) {
            return 0.0;
        }
        long fresh = combo.picks().values().stream()
                .filter(c -> c.priceStatus() == PriceStatus.FRESH)
                .count();
        return clamp(fresh * 100.0 / combo.picks().size());
    }

    /** 生成逐槽位模板解释，型号全部来自组合事实清单。 */
    private RecommendedBuild toRecommendedBuild(BuildCombination combo, double score) {
        Map<Slot, String> explanations = new EnumMap<>(Slot.class);
        for (Map.Entry<Slot, CandidateHardware> entry : combo.picks().entrySet()) {
            Slot slot = entry.getKey();
            CandidateHardware pick = entry.getValue();
            String reason = pick.priceStatus() == PriceStatus.REFERENCE_PRICE
                    ? "价格可能已变动" : "预算内当前可用";
            explanations.put(slot, slot.getLabel() + "选 " + pick.brand() + " " + pick.model()
                    + "，" + reason + "。");
        }
        return new RecommendedBuild(combo.picks(), combo.totalPrice(), score,
                combo.compatResults(), explanations, combo.referencePriceCount());
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(100.0, value));
    }

    private record ScoredCombination(BuildCombination combination, double score, int order) {
    }
}
