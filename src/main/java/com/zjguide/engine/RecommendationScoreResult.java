package com.zjguide.engine;

import java.util.Map;

/**
 * 综合评分结果。
 *
 * @param totalScore       综合分，0~100
 * @param usedScores       本次实际参与合成的维度分数
 * @param effectiveWeights 本次实际生效的归一化权重；其合计为 1
 */
public record RecommendationScoreResult(double totalScore,
                                        Map<ScoreDimension, Double> usedScores,
                                        Map<ScoreDimension, Double> effectiveWeights) {
}
