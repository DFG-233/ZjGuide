package com.zjguide.engine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.price.PriceStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * R02 组合搜索（≤500 组）。
 *
 * <p>在 R01 输出的各槽位候选池内做有序优先枚举，逐组合做预算控制与兼容过滤：
 * 总价超预算或含 BLOCK 的组合被剔除，WARN 保留并随组合带到 R04。
 * 本类不打分、不取前三、不展示、不保存，也不重新计价——单价一律取 R01 候选
 * 已封装的 P02 有效最低价。</p>
 */
@Service
public class CombinationSearchService {

    /** 合格组合上限（FR-AI-05）。 */
    public static final int MAX_COMBINATIONS = 500;
    /** 原始枚举安全闸：即便合格组合不足 500，枚举到此即停，防止候选池病态膨胀。 */
    public static final int MAX_ENUMERATED = 20000;

    private final HardwareMapper hardwareMapper;
    private final CompatEngine compatEngine;

    public CombinationSearchService(HardwareMapper hardwareMapper, CompatEngine compatEngine) {
        this.hardwareMapper = hardwareMapper;
        this.compatEngine = compatEngine;
    }

    /**
     * 在 R01 候选池内搜索预算内、无阻断的组合。
     *
     * @param filtered R01 输出，不修改
     * @param budget   总预算，组合总价硬上限
     * @return 合格组合（最多 500，有序枚举顺序）与提示
     */
    public CombinationSearchResult search(CandidateFilterResult filtered, int budget) {
        List<String> notes = new ArrayList<>();
        if (filtered == null || filtered.candidates() == null) {
            notes.add("候选池为空，未生成组合");
            return new CombinationSearchResult(List.of(), notes);
        }
        notes.addAll(filtered.notes() == null ? List.of() : filtered.notes());

        // 固定槽位顺序，过滤掉 R01 未产出候选的槽位
        List<Slot> slots = Arrays.stream(Slot.values())
                .filter(slot -> {
                    List<CandidateHardware> pool = filtered.candidates().get(slot);
                    return pool != null && !pool.isEmpty();
                })
                .toList();
        if (slots.isEmpty()) {
            notes.add("所有槽位均无候选，未生成组合");
            return new CombinationSearchResult(List.of(), notes);
        }

        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        Set<Long> allHardwareIds = new LinkedHashSet<>();
        for (Slot slot : slots) {
            List<CandidateHardware> pool = List.copyOf(filtered.candidates().get(slot));
            pools.put(slot, pool);
            pool.forEach(c -> allHardwareIds.add(c.hardwareId()));
        }

        // 一次性批量查硬件，供兼容校验装配槽位映射
        Map<Long, Hardware> hardwareById = allHardwareIds.isEmpty()
                ? Map.of()
                : hardwareMapper.selectList(new LambdaQueryWrapper<Hardware>()
                        .in(Hardware::getId, allHardwareIds)).stream()
                        .collect(Collectors.toMap(Hardware::getId, Function.identity(), (a, b) -> a));

        BigDecimal budgetAmount = BigDecimal.valueOf(budget);
        List<BuildCombination> accepted = new ArrayList<>();
        int[] index = new int[slots.size()]; // 全 0 起步，最低位先增
        int enumerated = 0;
        boolean enumerationLimitHit = false;

        while (enumerated < MAX_ENUMERATED && accepted.size() < MAX_COMBINATIONS) {
            EnumMap<Slot, CandidateHardware> picks = new EnumMap<>(Slot.class);
            BigDecimal total = BigDecimal.ZERO;
            boolean priceAvailable = true;
            for (int i = 0; i < slots.size(); i++) {
                CandidateHardware pick = pools.get(slots.get(i)).get(index[i]);
                picks.put(slots.get(i), pick);
                if (pick.price() == null) {
                    priceAvailable = false;
                    break;
                }
                total = total.add(pick.price());
            }
            enumerated++;

            // 预算剪枝：缺价候选（不应出现，但防御性处理）或超预算直接跳过
            if (priceAvailable && total.compareTo(budgetAmount) <= 0) {
                BuildCombination combination = compatibleCombination(picks, total, hardwareById);
                if (combination != null) {
                    accepted.add(combination);
                }
            }

            if (accepted.size() >= MAX_COMBINATIONS) {
                break;
            }
            if (!increment(index, pools, slots)) {
                break; // 所有组合已枚举完
            }
        }

        if (enumerated >= MAX_ENUMERATED && accepted.size() < MAX_COMBINATIONS) {
            enumerationLimitHit = true;
        }
        if (accepted.isEmpty()) {
            notes.add("预算内没有通过兼容校验的组合");
        }
        if (enumerationLimitHit) {
            notes.add("枚举组合数达到上限 " + MAX_ENUMERATED + "，已停止搜索");
        } else if (accepted.size() >= MAX_COMBINATIONS) {
            notes.add("组合数达到上限 " + MAX_COMBINATIONS + "，已停止搜索");
        }
        return new CombinationSearchResult(accepted, notes);
    }

    /** 构造兼容校验结果：含 BLOCK 返回 null；否则返回保留 WARN 的组合。 */
    private BuildCombination compatibleCombination(EnumMap<Slot, CandidateHardware> picks,
                                                   BigDecimal total,
                                                   Map<Long, Hardware> hardwareById) {
        EnumMap<Slot, Hardware> selected = new EnumMap<>(Slot.class);
        for (Map.Entry<Slot, CandidateHardware> entry : picks.entrySet()) {
            Hardware hardware = hardwareById.get(entry.getValue().hardwareId());
            if (hardware == null) {
                // 候选引用的硬件查不到，按不可兼容处理
                return null;
            }
            selected.put(entry.getKey(), hardware);
        }
        List<CompatResult> compatResults = compatEngine.check(selected);
        boolean blocked = compatResults.stream()
                .anyMatch(r -> r.level() == CompatLevel.BLOCK);
        if (blocked) {
            return null;
        }
        int referenceCount = 0;
        for (CandidateHardware pick : picks.values()) {
            if (pick.priceStatus() == PriceStatus.REFERENCE_PRICE) {
                referenceCount++;
            }
        }
        return new BuildCombination(picks, total, referenceCount, compatResults);
    }

    /**
     * 混合基数递增：最低位（显示器方向）先增，满则向高位进位。
     *
     * @return false 表示已枚举完所有组合
     */
    private boolean increment(int[] index, Map<Slot, List<CandidateHardware>> pools, List<Slot> slots) {
        for (int i = index.length - 1; i >= 0; i--) {
            Slot slot = slots.get(i);
            int size = pools.get(slot).size();
            if (index[i] + 1 < size) {
                index[i]++;
                return true;
            }
            index[i] = 0; // 进位
        }
        return false;
    }
}
