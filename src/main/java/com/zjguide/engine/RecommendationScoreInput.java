package com.zjguide.engine;

/**
 * 推荐评分输入：四个维度都应是 0~100 的归一化分数。
 *
 * <p>{@code null}、NaN、无穷大或超出 0~100 的值由评分器按“缺失”处理，
 * 不参与合成，也不按默认值补分。</p>
 */
public record RecommendationScoreInput(Double performance,
                                        Double value,
                                        Double popularity,
                                        Double priceStability) {

    public static RecommendationScoreInput empty() {
        return new RecommendationScoreInput(null, null, null, null);
    }

    /** 按维度读取分数。 */
    public Double score(ScoreDimension dimension) {
        return switch (dimension) {
            case PERFORMANCE -> performance;
            case VALUE -> value;
            case POPULARITY -> popularity;
            case PRICE_STABILITY -> priceStability;
        };
    }
}
