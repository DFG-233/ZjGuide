package com.zjguide.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R03 评分算法单元测试：只验证分数合成，不依赖外部数据。
 */
class RecommendationScorerTest {

    private final RecommendationScorer scorer = new RecommendationScorer();

    @Test
    void defaultWeightsShouldCombineFourDimensions() {
        RecommendationScoreResult result = scorer.score(
                new RecommendationScoreInput(80.0, 70.0, 60.0, 50.0));

        assertEquals(71.0, result.totalScore(), 0.0001);
        assertEquals(4, result.usedScores().size());
        assertEquals(0.45, result.effectiveWeights().get(ScoreDimension.PERFORMANCE), 0.0001);
        assertEquals(0.30, result.effectiveWeights().get(ScoreDimension.VALUE), 0.0001);
        assertEquals(0.15, result.effectiveWeights().get(ScoreDimension.POPULARITY), 0.0001);
        assertEquals(0.10, result.effectiveWeights().get(ScoreDimension.PRICE_STABILITY), 0.0001);
    }

    @Test
    void missingDimensionsShouldRenormalizeRemainingWeights() {
        RecommendationScoreResult result = scorer.score(
                new RecommendationScoreInput(80.0, 70.0, null, null));

        assertEquals(76.0, result.totalScore(), 0.0001);
        assertEquals(2, result.usedScores().size());
        assertEquals(0.60, result.effectiveWeights().get(ScoreDimension.PERFORMANCE), 0.0001);
        assertEquals(0.40, result.effectiveWeights().get(ScoreDimension.VALUE), 0.0001);
    }

    @Test
    void outOfRangeScoresShouldBeIgnored() {
        RecommendationScoreResult result = scorer.score(
                new RecommendationScoreInput(-1.0, 120.0, 100.0, Double.NaN));

        assertEquals(100.0, result.totalScore(), 0.0001);
        assertEquals(1, result.usedScores().size());
        assertTrue(result.usedScores().containsKey(ScoreDimension.POPULARITY));
        assertEquals(1.0, result.effectiveWeights().get(ScoreDimension.POPULARITY), 0.0001);
    }

    @Test
    void allMissingShouldReturnZero() {
        RecommendationScoreResult result = scorer.score(RecommendationScoreInput.empty());

        assertEquals(0.0, result.totalScore(), 0.0001);
        assertTrue(result.usedScores().isEmpty());
        assertTrue(result.effectiveWeights().isEmpty());
    }

    @Test
    void nullInputShouldReturnZero() {
        RecommendationScoreResult result = scorer.score(null);

        assertEquals(0.0, result.totalScore(), 0.0001);
        assertTrue(result.usedScores().isEmpty());
    }

    @Test
    void customWeightsShouldBeUsed() {
        RecommendationScorer custom = new RecommendationScorer(new ScoreWeights(0.5, 0.5, 0.0, 0.0));

        RecommendationScoreResult result = custom.score(
                new RecommendationScoreInput(60.0, 80.0, null, null));

        assertEquals(70.0, result.totalScore(), 0.0001);
        assertEquals(0.5, result.effectiveWeights().get(ScoreDimension.PERFORMANCE), 0.0001);
        assertEquals(0.5, result.effectiveWeights().get(ScoreDimension.VALUE), 0.0001);
    }

    @Test
    void zeroWeightOnAvailableDimensionShouldReturnZero() {
        RecommendationScorer custom = new RecommendationScorer(new ScoreWeights(1.0, 0.0, 0.0, 0.0));

        RecommendationScoreResult result = custom.score(
                new RecommendationScoreInput(null, 80.0, null, null));

        assertEquals(0.0, result.totalScore(), 0.0001);
        assertTrue(result.usedScores().isEmpty());
        assertTrue(result.effectiveWeights().isEmpty());
    }

    @Test
    void invalidWeightsShouldBeRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new ScoreWeights(-0.1, 0.4, 0.4, 0.3));
        assertThrows(IllegalArgumentException.class,
                () -> new ScoreWeights(0.0, 0.0, 0.0, 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> new ScoreWeights(Double.NaN, 0.3, 0.2, 0.1));
    }
}
