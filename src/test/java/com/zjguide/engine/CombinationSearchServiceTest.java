package com.zjguide.engine;

import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.price.PriceStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * R02 组合搜索算法测试。
 *
 * <p>HardwareMapper 用 mock 提供受控硬件；CompatEngine 用真实实例，确保 BLOCK/WARN
 * 过滤按 11 条规则真实执行。价格取 R01 候选封装值，不重复测 P02。</p>
 */
@ExtendWith(MockitoExtension.class)
class CombinationSearchServiceTest {

    @Mock
    private HardwareMapper hardwareMapper;

    private CombinationSearchService service;
    private final AtomicLong idSeq = new AtomicLong(0);

    @BeforeEach
    void setUp() {
        service = new CombinationSearchService(hardwareMapper, new CompatEngine());
    }

    @Test
    void combinationsShouldCapAt500AndNoteIt() {
        // 5 槽位 × 各 5 候选 = 3125 组合，全部通过兼容（空 compatTags 仅 WARN）
        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        List<Hardware> hardware = new ArrayList<>();
        for (Slot slot : List.of(Slot.CPU, Slot.MOTHERBOARD, Slot.RAM, Slot.GPU, Slot.SSD)) {
            List<CandidateHardware> pool = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                long id = nextId();
                pool.add(candidate(id, slot, 100, PriceStatus.FRESH, "M" + id));
                hardware.add(hardware(id, slot.name(), "{}"));
            }
            pools.put(slot, pool);
        }
        when(hardwareMapper.selectList(any())).thenReturn(hardware);

        CombinationSearchResult result = service.search(filtered(pools, List.of()), 100000);

        assertEquals(500, result.combinations().size());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("上限 500")));
    }

    @Test
    void shouldEnumerateHeadCandidatesFirst() {
        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        List<Hardware> hardware = new ArrayList<>();
        Map<Slot, String> headModel = new EnumMap<>(Slot.class);
        for (Slot slot : List.of(Slot.CPU, Slot.MOTHERBOARD, Slot.RAM, Slot.GPU, Slot.SSD)) {
            List<CandidateHardware> pool = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                long id = nextId();
                String model = "M" + id;
                pool.add(candidate(id, slot, 100, PriceStatus.FRESH, model));
                hardware.add(hardware(id, slot.name(), "{}"));
                if (i == 0) {
                    headModel.put(slot, model);
                }
            }
            pools.put(slot, pool);
        }
        when(hardwareMapper.selectList(any())).thenReturn(hardware);

        CombinationSearchResult result = service.search(filtered(pools, List.of()), 100000);

        assertTrue(result.combinations().size() >= 2);
        BuildCombination first = result.combinations().get(0);
        for (Slot slot : pools.keySet()) {
            assertEquals(headModel.get(slot), first.pick(slot).model(),
                    "首个组合应取各槽位头部候选：" + slot);
        }
        // 最低位（SSD）先递增：第二个组合仅 SSD 换成第二个候选
        BuildCombination second = result.combinations().get(1);
        assertEquals(pools.get(Slot.SSD).get(1).hardwareId(), second.pick(Slot.SSD).hardwareId());
        assertEquals(first.pick(Slot.CPU).hardwareId(), second.pick(Slot.CPU).hardwareId());
    }

    @Test
    void shouldRejectOverBudgetCombinations() {
        long cheap = nextId();
        long expensive = nextId();
        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        pools.put(Slot.CPU, List.of(
                candidate(cheap, Slot.CPU, 100, PriceStatus.FRESH, "cheap"),
                candidate(expensive, Slot.CPU, 2000, PriceStatus.FRESH, "expensive")));
        when(hardwareMapper.selectList(any())).thenReturn(List.of(
                hardware(cheap, "CPU", "{}"), hardware(expensive, "CPU", "{}")));

        CombinationSearchResult result = service.search(filtered(pools, List.of()), 500);

        assertEquals(1, result.combinations().size());
        assertEquals(cheap, result.combinations().get(0).pick(Slot.CPU).hardwareId());
        assertEquals(0, BigDecimal.valueOf(100).compareTo(result.combinations().get(0).totalPrice()));
    }

    @Test
    void shouldDropBlockedCombination() {
        long cpu = nextId();
        long board = nextId();
        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        pools.put(Slot.CPU, List.of(candidate(cpu, Slot.CPU, 100, PriceStatus.FRESH, "cpu")));
        pools.put(Slot.MOTHERBOARD, List.of(candidate(board, Slot.MOTHERBOARD, 100, PriceStatus.FRESH, "mb")));
        // FR-CP-01：CPU AM5 与主板 LGA1700 插槽不匹配 => BLOCK
        when(hardwareMapper.selectList(any())).thenReturn(List.of(
                hardware(cpu, "CPU", "{\"socket\":\"AM5\"}"),
                hardware(board, "MOTHERBOARD", "{\"socket\":\"LGA1700\"}")));

        CombinationSearchResult result = service.search(filtered(pools, List.of()), 100000);

        assertTrue(result.combinations().isEmpty());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("没有通过兼容校验")));
    }

    @Test
    void shouldKeepWarnAndPreserveReferencePrice() {
        long cpu = nextId();
        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        pools.put(Slot.CPU, List.of(candidate(cpu, Slot.CPU, 100, PriceStatus.REFERENCE_PRICE, "cpu")));
        when(hardwareMapper.selectList(any())).thenReturn(List.of(hardware(cpu, "CPU", "{}")));

        CombinationSearchResult result = service.search(filtered(pools, List.of()), 100000);

        assertEquals(1, result.combinations().size());
        BuildCombination combo = result.combinations().get(0);
        assertEquals(1, combo.referencePriceCount());
        assertFalse(combo.compatResults().isEmpty());
        assertTrue(combo.compatResults().stream().anyMatch(r -> r.level() == CompatLevel.WARN));
        assertTrue(combo.compatResults().stream().noneMatch(r -> r.level() == CompatLevel.BLOCK));
    }

    @Test
    void shouldReturnEmptyWhenAllPoolsEmpty() {
        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        pools.put(Slot.CPU, List.of());

        CombinationSearchResult result = service.search(filtered(pools, List.of("R01 提示")), 100000);

        assertTrue(result.combinations().isEmpty());
        assertTrue(result.notes().contains("R01 提示"));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("均无候选")));
    }

    @Test
    void shouldReturnEmptyForNullInput() {
        CombinationSearchResult result = service.search(null, 100000);
        assertTrue(result.combinations().isEmpty());
        assertNotNull(result.notes());
    }

    @Test
    void shouldStopAtEnumerationGuardWhenNothingPasses() {
        // 单槽位 20001 个候选：组合数超过安全闸 20000，且预算全部超（无合格组合）
        // 应在枚举到 20000 时停止，而不是枚举全部 20001
        Map<Slot, List<CandidateHardware>> pools = new EnumMap<>(Slot.class);
        List<CandidateHardware> pool = new ArrayList<>();
        for (int i = 0; i < CombinationSearchService.MAX_ENUMERATED + 1; i++) {
            long id = nextId();
            pool.add(candidate(id, Slot.CPU, 99999, PriceStatus.FRESH, "M" + id));
        }
        pools.put(Slot.CPU, pool);
        when(hardwareMapper.selectList(any())).thenReturn(List.of());

        CombinationSearchResult result = service.search(filtered(pools, List.of()), 1);

        assertTrue(result.combinations().isEmpty());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("枚举组合数达到上限")));
    }

    private long nextId() {
        return idSeq.incrementAndGet();
    }

    private Hardware hardware(long id, String category, String compatTags) {
        Hardware h = new Hardware();
        h.setId(id);
        h.setCategory(category);
        h.setBrand("Brand");
        h.setModel("M" + id);
        h.setParams("{}");
        h.setCompatTags(compatTags);
        h.setPerfScore(50);
        h.setStatus(1);
        return h;
    }

    private CandidateHardware candidate(long id, Slot slot, int price, PriceStatus status, String model) {
        return new CandidateHardware(id, slot, "Brand", model, BigDecimal.valueOf(price), status, 50, false);
    }

    private CandidateFilterResult filtered(Map<Slot, List<CandidateHardware>> pools, List<String> notes) {
        Map<Slot, BigDecimal> budgets = new LinkedHashMap<>();
        return new CandidateFilterResult(budgets, pools, notes);
    }
}
