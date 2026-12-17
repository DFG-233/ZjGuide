package com.zjguide.engine;

import java.util.EnumMap;
import java.util.Map;

/**
 * 推荐方案综合评分（FR-AI-06）。
 *
 * <p>本类只负责“归一化分数 + 权重”的合成：四个维度分数由调用方提供，
 * 不在本类中猜测热度或价格稳定性来源，也不访问硬件/价格接口。
 * 缺失维度按剩余有效权重重新归一化；若所有维度缺失，或可用维度的权重合计为 0，返回 0 分。</p>
 */
public class RecommendationScorer {

    private static final double MIN_SCORE = 0.0;
    private static final double MAX_SCORE = 100.0;

    private final ScoreWeights weights;

    public RecommendationScorer() {
        this(ScoreWeights.DEFAULT);
    }

    public RecommendationScorer(ScoreWeights weights) {
        if (weights == null) {
            throw new IllegalArgumentException("权重不能为空");
        }
        this.weights = weights;
    }

    /** 使用默认权重评分。 */
    public RecommendationScoreResult score(RecommendationScoreInput input) {
        RecommendationScoreInput safe = input == null ? RecommendationScoreInput.empty() : input;

        Map<ScoreDimension, Double> usedScores = new EnumMap<>(ScoreDimension.class);
        for (ScoreDimension dimension : ScoreDimension.values()) {
            Double raw = safe.score(dimension);
            if (isValid(raw)) {
                usedScores.put(dimension, raw);
            }
        }
        if (usedScores.isEmpty()) {
            return new RecommendationScoreResult(0.0, Map.of(), Map.of());
        }

        double availableWeight = 0.0;
        for (ScoreDimension dimension : usedScores.keySet()) {
            availableWeight += weights.weight(dimension);
        }
        if (availableWeight <= 0) {
            return new RecommendationScoreResult(0.0, Map.of(), Map.of());
        }

        double total = 0.0;
        Map<ScoreDimension, Double> effectiveWeights = new EnumMap<>(ScoreDimension.class);
        for (Map.Entry<ScoreDimension, Double> entry : usedScores.entrySet()) {
            double effective = weights.weight(entry.getKey()) / availableWeight;
            effectiveWeights.put(entry.getKey(), effective);
            total += effective * entry.getValue();
        }

        return new RecommendationScoreResult(round(total), Map.copyOf(usedScores), Map.copyOf(effectiveWeights));
    }

    private static boolean isValid(Double value) {
        return value != null
                && !value.isNaN()
                && !value.isInfinite()
                && value >= MIN_SCORE
                && value <= MAX_SCORE;
    }

    private static double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
