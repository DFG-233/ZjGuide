package com.zjguide.engine;

import java.util.EnumMap;
import java.util.Map;

/**
 * FR-AI-06 的四项权重。默认值为需求给定的 0.45/0.30/0.15/0.10。
 *
 * <p>权重允许自定义，但必须非负且合计大于 0。实际合成时会按合计归一化，
 * 因此调用方不需要保证合计恰好等于 1。</p>
 */
public record ScoreWeights(double performance, double value, double popularity, double priceStability) {

    public static final ScoreWeights DEFAULT = new ScoreWeights(0.45, 0.30, 0.15, 0.10);

    public ScoreWeights {
        if (!isFinite(performance) || !isFinite(value) || !isFinite(popularity) || !isFinite(priceStability)) {
            throw new IllegalArgumentException("权重必须是有限数字");
        }
        if (performance < 0 || value < 0 || popularity < 0 || priceStability < 0) {
            throw new IllegalArgumentException("权重不能为负数");
        }
        double sum = performance + value + popularity + priceStability;
        if (sum <= 0) {
            throw new IllegalArgumentException("权重之和必须大于 0");
        }
    }

    /** 返回四项权重之和，用于归一化。 */
    public double total() {
        return performance + value + popularity + priceStability;
    }

    /** 按维度读取权重。 */
    public double weight(ScoreDimension dimension) {
        return switch (dimension) {
            case PERFORMANCE -> performance;
            case VALUE -> value;
            case POPULARITY -> popularity;
            case PRICE_STABILITY -> priceStability;
        };
    }

    /** 返回合计为 1 的有效权重。 */
    public Map<ScoreDimension, Double> normalized() {
        double sum = total();
        Map<ScoreDimension, Double> result = new EnumMap<>(ScoreDimension.class);
        for (ScoreDimension dimension : ScoreDimension.values()) {
            result.put(dimension, weight(dimension) / sum);
        }
        return result;
    }

    private static boolean isFinite(double number) {
        return !Double.isNaN(number) && !Double.isInfinite(number);
    }
}
