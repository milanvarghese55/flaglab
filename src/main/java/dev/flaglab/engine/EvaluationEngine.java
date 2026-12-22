package dev.flaglab.engine;

import dev.flaglab.domain.AssignmentReason;
import dev.flaglab.domain.ExperimentStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class EvaluationEngine {

    private final HashBucketingEngine bucketingEngine;
    private final TargetingEngine targetingEngine;

    public EvaluationEngine(HashBucketingEngine bucketingEngine, TargetingEngine targetingEngine) {
        this.bucketingEngine = bucketingEngine;
        this.targetingEngine = targetingEngine;
    }

    public EvaluationResult evaluate(ExperimentSnapshot experiment, String userId, Map<String, Object> attributes) {
        VariantSnapshot defaultVariant = experiment.variant(experiment.defaultVariantKey());

        String override = experiment.overrides().get(userId);
        if (override != null) {
            VariantSnapshot variant = experiment.variant(override);
            return result(experiment, userId, variant, true, AssignmentReason.OVERRIDE);
        }

        if (experiment.status() != ExperimentStatus.RUNNING) {
            return result(experiment, userId, defaultVariant, false, AssignmentReason.NOT_RUNNING);
        }

        if (!targetingEngine.matches(experiment.rules(), attributes)) {
            return result(experiment, userId, defaultVariant, false, AssignmentReason.NOT_TARGETED);
        }

        if (!bucketingEngine.inRollout(experiment.key(), experiment.salt(), userId, experiment.rolloutBps())) {
            return result(experiment, userId, defaultVariant, false, AssignmentReason.OUTSIDE_ROLLOUT);
        }

        int variantBucket = bucketingEngine.variantBucket(experiment.key(), experiment.salt(), userId);
        List<HashBucketingEngine.WeightedVariant> weights = experiment.variants().stream()
                .map(v -> new HashBucketingEngine.WeightedVariant(v.key(), v.weightBps()))
                .toList();
        String selected = bucketingEngine.selectVariant(variantBucket, weights);
        VariantSnapshot variant = experiment.variant(selected);
        return result(experiment, userId, variant, true, AssignmentReason.BUCKETED);
    }

    private static EvaluationResult result(
            ExperimentSnapshot experiment,
            String userId,
            VariantSnapshot variant,
            boolean inExperiment,
            AssignmentReason reason
    ) {
        return new EvaluationResult(
                experiment.key(),
                userId,
                inExperiment,
                variant.key(),
                variant.payload(),
                reason
        );
    }

    public record EvaluationResult(
            String experimentKey,
            String userId,
            boolean inExperiment,
            String variant,
            Map<String, Object> payload,
            AssignmentReason reason
    ) {
    }

    public record ExperimentSnapshot(
            String key,
            ExperimentStatus status,
            int rolloutBps,
            String salt,
            String defaultVariantKey,
            List<VariantSnapshot> variants,
            List<TargetingEngine.RuleSnapshot> rules,
            Map<String, String> overrides
    ) {
        public VariantSnapshot variant(String key) {
            return variants.stream()
                    .filter(v -> v.key().equals(key))
                    .findFirst()
                    .orElse(variants.get(0));
        }
    }

    public record VariantSnapshot(String key, int weightBps, boolean control, Map<String, Object> payload) {
    }
}
