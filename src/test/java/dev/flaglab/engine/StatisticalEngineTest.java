package dev.flaglab.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatisticalEngineTest {

    private final StatisticalEngine engine = new StatisticalEngine();

    @Test
    void twoProportionZTestMatchesReferenceValues() {
        StatisticalEngine.TwoProportionResult result = engine.twoProportionZTest(100, 1000, 130, 1000);
        assertEquals(0.10, result.controlRate(), 1e-12);
        assertEquals(0.13, result.treatmentRate(), 1e-12);
        assertEquals(0.03, result.absoluteLift(), 1e-12);
        assertEquals(0.30, result.relativeLift(), 1e-12);
        assertEquals(2.102740605622114, result.zScore(), 1e-6);
        assertEquals(0.03548845046647475, result.pValue(), 1e-5);
    }

    @Test
    void twoSidedPValueAtClassicCriticalZ() {
        assertEquals(0.05, Distributions.twoSidedNormalPValue(1.959963984540054), 1e-5);
        assertEquals(0.5, Distributions.normalCdf(0.0), 1e-7);
        assertEquals(0.975, Distributions.normalCdf(1.959963984540054), 1e-5);
    }

    @Test
    void wilsonIntervalsMatchReferenceValues() {
        StatisticalEngine.ConfidenceInterval fifty = engine.wilsonInterval(50, 100, 0.05);
        assertEquals(0.4038315303659956, fifty.low(), 1e-6);
        assertEquals(0.5961684696340044, fifty.high(), 1e-6);

        StatisticalEngine.ConfidenceInterval ten = engine.wilsonInterval(10, 100, 0.05);
        assertEquals(0.0552291370606751, ten.low(), 1e-6);
        assertEquals(0.17436566150491345, ten.high(), 1e-6);

        StatisticalEngine.ConfidenceInterval zero = engine.wilsonInterval(0, 10, 0.05);
        assertEquals(0.0, zero.low(), 1e-9);
        assertEquals(0.2775327998628892, zero.high(), 1e-5);
    }

    @Test
    void srmChiSquareDetectsImbalance() {
        StatisticalEngine.SrmResult balanced = engine.sampleRatioMismatch(new long[]{5010, 4990}, new double[]{50, 50});
        assertFalse(balanced.mismatch());
        assertTrue(balanced.pValue() > 0.001);

        StatisticalEngine.SrmResult skewed = engine.sampleRatioMismatch(new long[]{5200, 4800}, new double[]{50, 50});
        assertEquals(16.0, skewed.chiSquare(), 1e-9);
        assertEquals(6.334248366623977e-05, skewed.pValue(), 1e-6);
        assertTrue(skewed.mismatch());
    }

    @Test
    void chiSquareSurvivalAtFivePercentCriticalValue() {
        assertEquals(0.05, Distributions.chiSquareSurvival(3.841458820694124, 1), 1e-4);
    }

    @Test
    void sampleSizeMatchesStandardPlanningFormula() {
        StatisticalEngine.SampleSizeResult result = engine.sampleSize(0.10, 0.02, false, 0.05, 0.80);
        assertEquals(0.12, result.treatmentRate(), 1e-12);
        assertEquals(3841, result.sampleSizePerArm());
        assertEquals(7682, result.totalSampleSize());
    }

    @Test
    void inverseNormalMatchesKnownQuantiles() {
        assertEquals(1.959963984540054, Distributions.normalQuantile(0.975), 1e-5);
        assertEquals(0.841621233572914, Distributions.normalQuantile(0.80), 1e-5);
    }
}
