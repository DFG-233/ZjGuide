package com.zjguide.engine;

import com.zjguide.domain.entity.Hardware;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 兼容校验引擎。
 *
 * <p>职责与约束：</p>
 * <ul>
 *   <li>判定逻辑写在本类及规则实现中，数据库只存阈值、开关与文案；</li>
 *   <li>不得解析或执行数据库中的任意表达式（防注入）；</li>
 *   <li>未选满九件时必须能给出「已知部分」的结论，不能把缺件当成通过。</li>
 * </ul>
 *
 * <p>当前为骨架：已列出 11 条规则的登记位置，尚未实现判定。
 * 每条规则补充实现后，建议同步增加正常、不通过、临界值与参数缺失的单测。</p>
 */
@Component
public class CompatEngine {

    /** 需求 FR-CP-01～11，共 11 条判定规则：7 block + 4 warn。 */
    public static final List<String> RULE_CODES = List.of(
            "FR-CP-01", "FR-CP-02", "FR-CP-03", "FR-CP-04", "FR-CP-05", "FR-CP-06",
            "FR-CP-07", "FR-CP-08", "FR-CP-09", "FR-CP-10", "FR-CP-11");

    /**
     * 对当前已选配件执行兼容校验。
     *
     * @param selected 已选槽位与硬件的映射，允许缺项
     * @return 逐条结果；无结论的规则不应返回 OK
     */
    public List<CompatResult> check(Map<Slot, Hardware> selected) {
        Map<Slot, Hardware> slots = new EnumMap<>(Slot.class);
        slots.putAll(selected);
        // TODO 丙包：按 FR-CP-01～11 逐条实现，block 与 warn 分开汇总。
        return List.of();
    }
}
