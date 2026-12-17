package com.zjguide.engine;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.engine.PricingService.PricedItem;
import com.zjguide.service.ai.Purpose;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.price.PriceStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * R01 候选筛选与预算分配。
 *
 * <p>只验证本任务算法：预算合计、用途差异、候选过滤与排序。价格来源通过 mock
 * 模拟 P02 已交付的 {@code priceOfBatch}，不重复测试 P01/P02。</p>
 */
@ExtendWith(MockitoExtension.class)
class CandidateFilterServiceTest {

    @Mock
    private HardwareMapper hardwareMapper;

    @Mock
    private PricingService pricingService;

    @InjectMocks
    private CandidateFilterService service;

    @Test
    void budgetShouldSumExactlyAndReserveMonitorShare() {
        when(hardwareMapper.selectList(any())).thenReturn(List.of());

        CandidateFilterResult result = service.filter(requirement(10000, Purpose.GAMING, null, true, null));

        BigDecimal sum = result.budgets().values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, BigDecimal.valueOf(10000).compareTo(sum));
        long monitorBudget = result.budgets().get(Slot.MONITOR).longValue();
        assertTrue(monitorBudget >= 1100 && monitorBudget <= 1300,
                "显示器应预留约 12% 预算，实际 " + monitorBudget);
        assertEquals(9, result.candidates().size());
    }

    @Test
    void withoutMonitorShouldGiveAllBudgetToCoreSlots() {
        when(hardwareMapper.selectList(any())).thenReturn(List.of());

        CandidateFilterResult result = service.filter(requirement(10000, Purpose.GAMING, null, false, null));

        assertFalse(result.budgets().containsKey(Slot.MONITOR));
        assertFalse(result.candidates().containsKey(Slot.MONITOR));
        BigDecimal coreSum = result.budgets().values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, BigDecimal.valueOf(10000).compareTo(coreSum));
    }

    @Test
    void purposeShouldShiftGpuBudget() {
        when(hardwareMapper.selectList(any())).thenReturn(List.of());

        CandidateFilterResult gaming = service.filter(requirement(10000, Purpose.GAMING, null, true, null));
        CandidateFilterResult office = service.filter(requirement(10000, Purpose.OFFICE, null, true, null));

        assertTrue(gaming.budgets().get(Slot.GPU).compareTo(office.budgets().get(Slot.GPU)) > 0,
                "游戏用途应给显卡更高预算");
    }

    @Test
    void shouldExcludeUnavailableAndOverBudgetPrices() {
        Hardware cheap = hardware(101, Slot.CPU, "AMD", "Cheap", 80, "{}");
        Hardware expensive = hardware(102, Slot.CPU, "AMD", "Expensive", 95, "{}");
        Hardware noPrice = hardware(103, Slot.CPU, "AMD", "NoPrice", 99, "{}");
        when(hardwareMapper.selectList(any())).thenReturn(List.of(cheap, expensive, noPrice));
        when(pricingService.priceOfBatch(anyCollection())).thenReturn(List.of(
                priced(101, "1000.00", PriceStatus.FRESH),
                priced(102, "5000.00", PriceStatus.FRESH),
                priced(103, null, PriceStatus.UNAVAILABLE)));

        CandidateFilterResult result = service.filter(requirement(10000, Purpose.GAMING, null, false, null));

        List<CandidateHardware> candidates = result.candidates().get(Slot.CPU);
        assertEquals(1, candidates.size());
        assertEquals(101L, candidates.get(0).hardwareId());
        assertTrue(result.notes().stream().anyMatch(note -> note.contains("显卡") || note.contains("预算")));
    }

    @Test
    void referencePriceShouldBeKeptInCandidate() {
        Hardware cpu = hardware(201, Slot.CPU, "Intel", "Ref-Only", 70, "{}");
        when(hardwareMapper.selectList(any())).thenReturn(List.of(cpu));
        when(pricingService.priceOfBatch(anyCollection())).thenReturn(List.of(
                priced(201, "800.00", PriceStatus.REFERENCE_PRICE)));

        CandidateFilterResult result = service.filter(requirement(10000, Purpose.GAMING, null, false, null));

        List<CandidateHardware> candidates = result.candidates().get(Slot.CPU);
        assertEquals(1, candidates.size());
        assertEquals(PriceStatus.REFERENCE_PRICE, candidates.get(0).priceStatus());
        assertEquals(0, new BigDecimal("800.00").compareTo(candidates.get(0).price()));
    }

    @Test
    void monitorResolutionShouldBeMinimumAndMonitorCanBeDisabled() {
        Hardware fhd = hardware(301, Slot.MONITOR, "AOC", "FHD", 40, "{\"resolution\":\"1080P\"}");
        Hardware twoK = hardware(302, Slot.MONITOR, "AOC", "2K", 55, "{\"resolution\":\"2K\"}");
        Hardware fourK = hardware(303, Slot.MONITOR, "Redmi", "4K", 65, "{\"resolution\":\"4K\"}");
        when(hardwareMapper.selectList(any())).thenReturn(List.of(fhd, twoK, fourK));
        when(pricingService.priceOfBatch(anyCollection())).thenReturn(List.of(
                priced(301, "600.00", PriceStatus.FRESH),
                priced(302, "600.00", PriceStatus.FRESH),
                priced(303, "600.00", PriceStatus.FRESH)));

        CandidateFilterResult withMonitor = service.filter(
                requirement(10000, Purpose.GAMING, "2K", true, null));
        List<CandidateHardware> monitors = withMonitor.candidates().get(Slot.MONITOR);
        assertEquals(2, monitors.size());
        assertEquals(Set.of(302L, 303L), monitors.stream()
                .map(CandidateHardware::hardwareId)
                .collect(Collectors.toSet()));

        CandidateFilterResult noMonitor = service.filter(
                requirement(10000, Purpose.GAMING, "2K", false, null));
        assertFalse(noMonitor.candidates().containsKey(Slot.MONITOR));
    }

    @Test
    void brandPreferenceShouldFilterPerSlotAndRelaxWhenNoMatch() {
        Hardware amdCpu = hardware(401, Slot.CPU, "AMD", "Ryzen", 80, "{}");
        Hardware intelCpu = hardware(402, Slot.CPU, "Intel", "Core", 90, "{}");
        Hardware pcCase = hardware(403, Slot.CASE, "Fractal", "Case", 50, "{}");
        when(hardwareMapper.selectList(any())).thenReturn(List.of(amdCpu, intelCpu, pcCase));
        when(pricingService.priceOfBatch(anyCollection())).thenReturn(List.of(
                priced(401, "1000.00", PriceStatus.FRESH),
                priced(402, "1000.00", PriceStatus.FRESH),
                priced(403, "300.00", PriceStatus.FRESH)));

        CandidateFilterResult result = service.filter(
                requirement(10000, Purpose.GAMING, null, false, "AMD"));

        List<CandidateHardware> cpus = result.candidates().get(Slot.CPU);
        assertEquals(1, cpus.size());
        assertEquals("AMD", cpus.get(0).brand());
        assertTrue(cpus.get(0).brandMatched());
        assertEquals(1, result.candidates().get(Slot.CASE).size());
        assertTrue(result.notes().stream().anyMatch(note -> note.contains("机箱：品牌偏好未匹配")));
    }

    @Test
    void shouldCapCandidatesToFive() {
        List<Hardware> cpus = new ArrayList<>();
        List<PricedItem> prices = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            long id = 500L + i;
            cpus.add(hardware(id, Slot.CPU, "AMD", "Model-" + i, 10 + i * 10, "{}"));
            prices.add(priced(id, "100.00", PriceStatus.FRESH));
        }
        when(hardwareMapper.selectList(any())).thenReturn(cpus);
        when(pricingService.priceOfBatch(anyCollection())).thenReturn(prices);

        CandidateFilterResult result = service.filter(requirement(10000, Purpose.GAMING, null, false, null));

        List<CandidateHardware> candidates = result.candidates().get(Slot.CPU);
        assertEquals(CandidateFilterService.MAX_CANDIDATES_PER_SLOT, candidates.size());
        assertEquals(70, candidates.get(0).perfScore());
    }

    @Test
    void invalidRequirementShouldReject() {
        BusinessException nullRequirement = assertThrows(BusinessException.class,
                () -> service.filter(null));
        assertEquals(ErrorCode.BAD_REQUEST, nullRequirement.getCode());

        AiRequirement incomplete = requirement(10000, Purpose.GAMING, null, true, null);
        incomplete.setMissingFields(List.of("budget"));
        BusinessException incompleteRequirement = assertThrows(BusinessException.class,
                () -> service.filter(incomplete));
        assertEquals(ErrorCode.BAD_REQUEST, incompleteRequirement.getCode());

        BusinessException zeroBudget = assertThrows(BusinessException.class,
                () -> service.filter(requirement(0, Purpose.GAMING, null, true, null)));
        assertEquals(ErrorCode.BAD_REQUEST, zeroBudget.getCode());

        BusinessException nullPurpose = assertThrows(BusinessException.class,
                () -> service.filter(requirement(10000, null, null, true, null)));
        assertEquals(ErrorCode.BAD_REQUEST, nullPurpose.getCode());
    }

    private Hardware hardware(long id, Slot slot, String brand, String model, int perfScore, String compatTags) {
        Hardware hardware = new Hardware();
        hardware.setId(id);
        hardware.setCategory(slot.name());
        hardware.setBrand(brand);
        hardware.setModel(model);
        hardware.setPerfScore(perfScore);
        hardware.setStatus(1);
        hardware.setCompatTags(compatTags);
        return hardware;
    }

    private PricedItem priced(long id, String price, PriceStatus status) {
        return new PricedItem(id, price == null ? null : new BigDecimal(price), "JD", status);
    }

    private AiRequirement requirement(int budget, Purpose purpose, String resolution,
                                      Boolean withMonitor, String brandPreference) {
        AiRequirement requirement = new AiRequirement();
        requirement.setBudget(budget);
        requirement.setPurpose(purpose);
        requirement.setResolution(resolution);
        requirement.setWithMonitor(withMonitor);
        requirement.setBrandPreference(brandPreference);
        requirement.setMissingFields(new ArrayList<>());
        return requirement;
    }
}
