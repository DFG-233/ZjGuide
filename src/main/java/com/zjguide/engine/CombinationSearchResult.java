package com.zjguide.engine;

import java.util.List;

/**
 * R02 组合搜索结果。
 *
 * @param combinations 合格组合，按有序优先枚举顺序，最多 500 套
 * @param notes        提示：含 R01 原样提示与本 PR 的截断/空结果提示
 */
public record CombinationSearchResult(
        List<BuildCombination> combinations,
        List<String> notes) {

    public CombinationSearchResult {
        combinations = List.copyOf(combinations);
        notes = List.copyOf(notes);
    }
}
