package com.zjguide.engine;

/**
 * 推荐评分的四个维度，名称与 FR-AI-06 保持一致。
 */
public enum ScoreDimension {
    PERFORMANCE("性能"),
    VALUE("性价比"),
    POPULARITY("热度"),
    PRICE_STABILITY("价格稳定性");

    private final String label;

    ScoreDimension(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
