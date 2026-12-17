package com.zjguide.service.ai.explain;

import com.zjguide.engine.RecommendedBuild;

import java.util.List;

/**
 * 选型解释结果（A04）。
 *
 * @param builds   解释后的方案列表（模型合格则替换，否则保留模板）
 * @param fallback 是否有方案退回了模板解释
 */
public record ExplainOutcome(List<RecommendedBuild> builds, boolean fallback) {
}
