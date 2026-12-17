package com.zjguide.service.ai.explain;

import com.zjguide.engine.CandidateHardware;
import com.zjguide.engine.RecommendedBuild;
import com.zjguide.engine.Slot;
import com.zjguide.service.price.PriceStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ExplanationGroundingTest {

    private RecommendedBuild build() {
        EnumMap<Slot, CandidateHardware> picks = new EnumMap<>(Slot.class);
        picks.put(Slot.CPU, new CandidateHardware(1L, Slot.CPU, "AMD", "Ryzen 7 7700X3D",
                BigDecimal.valueOf(2000), PriceStatus.FRESH, 95, false));
        picks.put(Slot.GPU, new CandidateHardware(2L, Slot.GPU, "NVIDIA", "RTX 4060",
                BigDecimal.valueOf(2500), PriceStatus.FRESH, 70, false));
        return new RecommendedBuild(picks, BigDecimal.valueOf(4500), 88.0, List.of(),
                Map.of(Slot.CPU, "cpu-template", Slot.GPU, "gpu-template"), 0);
    }

    private Map<Slot, String> valid() {
        EnumMap<Slot, String> map = new EnumMap<>(Slot.class);
        map.put(Slot.CPU, "AMD Ryzen 7 7700X3D 性能强，适合游戏。");
        map.put(Slot.GPU, "RTX 4060 价格 2500 元内表现稳定。");
        return map;
    }

    @Test
    void validExplanationsShouldPass() {
        assertNull(ExplanationGrounding.validate(build(), valid()));
    }

    @Test
    void outOfListModelShouldFailEntireBuild() {
        Map<Slot, String> map = valid();
        map.put(Slot.GPU, "RTX 4090 性能更强。");
        String error = ExplanationGrounding.validate(build(), map);
        assertNotNull(error);
    }

    @Test
    void unknownNumberShouldFail() {
        Map<Slot, String> map = valid();
        map.put(Slot.CPU, "频率 5600 稳定。");
        assertNotNull(ExplanationGrounding.validate(build(), map));
    }

    @Test
    void unitSuffixedNumberShouldPass() {
        Map<Slot, String> map = valid();
        map.put(Slot.CPU, "预算 5000 元内的好选择。");
        assertNull(ExplanationGrounding.validate(build(), map));
    }

    @Test
    void promiseWordShouldFail() {
        Map<Slot, String> map = valid();
        map.put(Slot.CPU, "闭眼入的好处理器。");
        assertNotNull(ExplanationGrounding.validate(build(), map));
    }

    @Test
    void missingSlotShouldFail() {
        EnumMap<Slot, String> map = new EnumMap<>(Slot.class);
        map.put(Slot.CPU, valid().get(Slot.CPU));
        assertNotNull(ExplanationGrounding.validate(build(), map));
    }

    @Test
    void extraSlotShouldFail() {
        Map<Slot, String> map = valid();
        map.put(Slot.RAM, "内存稳定。");
        assertNotNull(ExplanationGrounding.validate(build(), map));
    }

    @Test
    void multiSentenceShouldFail() {
        Map<Slot, String> map = valid();
        map.put(Slot.CPU, "性能强。适合游戏。");
        assertNotNull(ExplanationGrounding.validate(build(), map));
    }
}
