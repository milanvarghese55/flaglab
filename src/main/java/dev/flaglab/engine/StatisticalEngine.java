package dev.flaglab.engine;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java statistical analysis for binomial conversion experiments.
 */
@Component
public class StatisticalEngine {

    public static final double DEFAULT_ALPHA = 0.05;

    public TwoProportionResult twoProportionZTest(long controlConversions, long controlN, long treatmentConversions, long treatmentN) {
        if (controlN <= 0 || treatmentN <= 0) {
            throw new IllegalArgumentException("Sample sizes must be positive");
        }
        double p1 = controlConversions / (double) controlN;
        double p2 = treatmentConversions / (double) treatmentN;
        double pooled = (controlConversions + treatmentConversions) / (double) (controlN + treatmentN);
        double se = Math.sqrt(pooled * (1.0 - pooled) * (1.0 / controlN + 1.0 / treatmentN));
        double z = se == 0.0 ? 0.0 : (p2 - p1) / se;
        double pValue = Distributions.twoSidedNormalPValue(z);
        ConfidenceInterval diffCi = differenceConfidenceInterval(p1, controlN, p2, treatmentN, DEFAULT_ALPHA);
        return new TwoProportionResult(p1, p2, p2 - p1, relativeLift(p1, p2), z, pValue, se, diffCi);
    }

    public ConfidenceInterval wilsonInterval(long successes, long n, double alpha) {
        if (n <= 0) {
            return new ConfidenceInterval(0.0, 0.0, 0.0);
        }
        double z = Distributions.normalQuantile(1.0 - alpha / 2.0);
        double phat = successes / (double) n;
        double z2 = z * z;
        double denom = 1.0 + z2 / n;
        double center = (phat + z2 / (2.0 * n)) / denom;
        double margin = (z * Math.sqrt((phat * (1.0 - phat) / n) + (z2 / (4.0 * n * n)))) / denom;
        double low = Math.max(0.0, center - margin);
        double high = Math.min(1.0, center + margin);
        return new ConfidenceInterval(low, high, 1.0 - alpha);
    }

    public ConfidenceInterval differenceConfidenceInterval(double p1, long n1, double p2, long n2, double alpha) {
        double z = Distributions.normalQuantile(1.0 - alpha / 2.0);
        double se = Math.sqrt(p1 * (1.0 - p1) / n1 + p2 * (1.0 - p2) / n2);
        double diff = p2 - p1;
        return new ConfidenceInterval(diff - z * se, diff + z * se, 1.0 - alpha);
    }

    public SrmResult sampleRatioMismatch(long[] observed, double[] expectedWeights) {
        if (observed.length != expectedWeights.length || observed.length < 2) {
            throw new IllegalArgumentException("SRM requires at least two variants with matching weights");
        }
        long total = 0;
        double weightSum = 0;
        for (int i = 0; i < observed.length; i++) {
            if (observed[i] < 0) {
                throw new IllegalArgumentException("Observed counts must be non-negative");
            }
            total += observed[i];
            weightSum += expectedWeights[i];
        }
        if (total == 0 || weightSum <= 0) {
            return new SrmResult(0.0, observed.length - 1, 1.0, false, List.of());
        }

        double chiSquare = 0.0;
        List<Double> expectedCounts = new ArrayList<>();
        for (int i = 0; i < observed.length; i++) {
            double expected = total * (expectedWeights[i] / weightSum);
            expectedCounts.add(expected);
            if (expected > 0) {
                double delta = observed[i] - expected;
                chiSquare += (delta * delta) / expected;
            }
        }
        int df = observed.length - 1;
        double pValue = Distributions.chiSquareSurvival(chiSquare, df);
        boolean mismatch = pValue < 0.001;
        return new SrmResult(chiSquare, df, pValue, mismatch, expectedCounts);
    }

    public SampleSizeResult sampleSize(double baselineRate, double mde, boolean relative, double alpha, double power) {
        if (baselineRate <= 0 || baselineRate >= 1) {
            throw new IllegalArgumentException("baselineRate must be in (0, 1)");
        }
        if (mde <= 0) {
            throw new IllegalArgumentException("mde must be positive");
        }
        if (alpha <= 0 || alpha >= 1 || power <= 0 || power >= 1) {
            throw new IllegalArgumentException("alpha and power must be in (0, 1)");
        }
        double p1 = baselineRate;
        double p2 = relative ? baselineRate * (1.0 + mde) : baselineRate + mde;
        if (p2 <= 0 || p2 >= 1) {
            throw new IllegalArgumentException("baseline + MDE must stay in (0, 1)");
        }
        double zAlpha = Distributions.normalQuantile(1.0 - alpha / 2.0);
        double zBeta = Distributions.normalQuantile(power);
        double pBar = (p1 + p2) / 2.0;
        double numerator = zAlpha * Math.sqrt(2.0 * pBar * (1.0 - pBar))
                + zBeta * Math.sqrt(p1 * (1.0 - p1) + p2 * (1.0 - p2));
        double n = (numerator * numerator) / ((p2 - p1) * (p2 - p1));
        long perArm = (long) Math.ceil(n);
        return new SampleSizeResult(p1, p2, Math.abs(p2 - p1), alpha, power, perArm, perArm * 2);
    }

    public double relativeLift(double controlRate, double treatmentRate) {
        if (controlRate == 0.0) {
            return treatmentRate == 0.0 ? 0.0 : Double.POSITIVE_INFINITY;
        }
        return (treatmentRate - controlRate) / controlRate;
    }

    public record ConfidenceInterval(double low, double high, double level) {
    }

    public record TwoProportionResult(
            double controlRate,
            double treatmentRate,
            double absoluteLift,
            double relativeLift,
            double zScore,
            double pValue,
            double standardError,
            ConfidenceInterval differenceCi
    ) {
    }

    public record SrmResult(
            double chiSquare,
            int degreesOfFreedom,
            double pValue,
            boolean mismatch,
            List<Double> expectedCounts
    ) {
    }

    public record SampleSizeResult(
            double baselineRate,
            double treatmentRate,
            double absoluteMde,
            double alpha,
            double power,
            long sampleSizePerArm,
            long totalSampleSize
    ) {
    }
}
