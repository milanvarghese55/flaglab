package dev.flaglab.engine;

import dev.flaglab.domain.AssignmentReason;
import dev.flaglab.domain.ExperimentStatus;
import dev.flaglab.domain.RuleOperator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetingAndEvaluationTest {

    private final TargetingEngine targetingEngine = new TargetingEngine();
    private final EvaluationEngine evaluationEngine = new EvaluationEngine(new HashBucketingEngine(), targetingEngine);

    @Test
    void targetingRulesSupportCommonOperators() {
        Map<String, Object> attrs = Map.of("country", "US", "plan", "pro", "beta", true);
        assertTrue(targetingEngine.matches(List.of(
                new TargetingEngine.RuleSnapshot("country", RuleOperator.IN, List.of("US", "CA")),
                new TargetingEngine.RuleSnapshot("plan", RuleOperator.EQ, List.of("pro")),
                new TargetingEngine.RuleSnapshot("beta", RuleOperator.EQ, List.of("true"))
        ), attrs));

        assertFalse(targetingEngine.matches(List.of(
                new TargetingEngine.RuleSnapshot("country", RuleOperator.EQ, List.of("DE"))
        ), attrs));

        assertTrue(targetingEngine.matches(List.of(
                new TargetingEngine.RuleSnapshot("country", RuleOperator.NEQ, List.of("DE"))
        ), attrs));

        assertFalse(targetingEngine.matches(List.of(
                new TargetingEngine.RuleSnapshot("missing", RuleOperator.EXISTS, List.of())
        ), attrs));
    }

    @Test
    void overrideBeatsBucketing() {
        EvaluationEngine.ExperimentSnapshot snapshot = snapshot(
                ExperimentStatus.RUNNING,
                10_000,
                Map.of("vip-user", "treatment"),
                List.of()
        );
        EvaluationEngine.EvaluationResult result = evaluationEngine.evaluate(snapshot, "vip-user", Map.of());
        assertEquals("treatment", result.variant());
        assertEquals(AssignmentReason.OVERRIDE, result.reason());
        assertTrue(result.inExperiment());
    }

    @Test
    void pausedExperimentsReturnDefaultVariant() {
        EvaluationEngine.ExperimentSnapshot snapshot = snapshot(ExperimentStatus.PAUSED, 10_000, Map.of(), List.of());
        EvaluationEngine.EvaluationResult result = evaluationEngine.evaluate(snapshot, "user-1", Map.of());
        assertEquals("control", result.variant());
        assertEquals(AssignmentReason.NOT_RUNNING, result.reason());
        assertFalse(result.inExperiment());
    }

    @Test
    void unmatchedTargetingReturnsDefault() {
        EvaluationEngine.ExperimentSnapshot snapshot = snapshot(
                ExperimentStatus.RUNNING,
                10_000,
                Map.of(),
                List.of(new TargetingEngine.RuleSnapshot("country", RuleOperator.EQ, List.of("US")))
        );
        EvaluationEngine.EvaluationResult result = evaluationEngine.evaluate(snapshot, "user-1", Map.of("country", "FR"));
        assertEquals(AssignmentReason.NOT_TARGETED, result.reason());
        assertEquals("control", result.variant());
    }

    @Test
    void zeroRolloutKeepsEveryoneOnDefault() {
        EvaluationEngine.ExperimentSnapshot snapshot = snapshot(ExperimentStatus.RUNNING, 0, Map.of(), List.of());
        EvaluationEngine.EvaluationResult result = evaluationEngine.evaluate(snapshot, "user-1", Map.of());
        assertEquals(AssignmentReason.OUTSIDE_ROLLOUT, result.reason());
        assertEquals("control", result.variant());
    }

    @Test
    void fullRolloutAssignsAVariantDeterministically() {
        EvaluationEngine.ExperimentSnapshot snapshot = snapshot(ExperimentStatus.RUNNING, 10_000, Map.of(), List.of());
        EvaluationEngine.EvaluationResult first = evaluationEngine.evaluate(snapshot, "user-42", Map.of());
        EvaluationEngine.EvaluationResult second = evaluationEngine.evaluate(snapshot, "user-42", Map.of());
        assertEquals(AssignmentReason.BUCKETED, first.reason());
        assertEquals(first.variant(), second.variant());
        assertTrue(first.variant().equals("control") || first.variant().equals("treatment"));
    }

    private static EvaluationEngine.ExperimentSnapshot snapshot(
            ExperimentStatus status,
            int rolloutBps,
            Map<String, String> overrides,
            List<TargetingEngine.RuleSnapshot> rules
    ) {
        return new EvaluationEngine.ExperimentSnapshot(
                "checkout",
                status,
                rolloutBps,
                "salt",
                "control",
                List.of(
                        new EvaluationEngine.VariantSnapshot("control", 5000, true, Map.of("color", "gray")),
                        new EvaluationEngine.VariantSnapshot("treatment", 5000, false, Map.of("color", "green"))
                ),
                rules,
                overrides
        );
    }
}
