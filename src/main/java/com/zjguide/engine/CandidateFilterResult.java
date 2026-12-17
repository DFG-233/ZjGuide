package com.zjguide.engine;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * R01 候选筛选结果。
 *
 * @param budgets    各槽位预算，合计等于用户总预算
 * @param candidates 各槽位候选池，按推荐优先顺序排列
 * @param notes      品牌偏好放宽、预算不足等提示
 */
public record CandidateFilterResult(
        Map<Slot, BigDecimal> budgets,
        Map<Slot, List<CandidateHardware>> candidates,
        List<String> notes) {
}
