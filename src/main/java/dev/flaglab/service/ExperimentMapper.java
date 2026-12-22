package dev.flaglab.service;

import dev.flaglab.domain.Experiment;
import dev.flaglab.domain.TargetingRule;
import dev.flaglab.domain.UserOverride;
import dev.flaglab.domain.Variant;
import dev.flaglab.engine.EvaluationEngine;
import dev.flaglab.engine.TargetingEngine;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ExperimentMapper {

    private ExperimentMapper() {
    }

    public static EvaluationEngine.ExperimentSnapshot toSnapshot(Experiment experiment) {
        List<EvaluationEngine.VariantSnapshot> variants = experiment.getVariants().stream()
                .map(v -> new EvaluationEngine.VariantSnapshot(
                        v.getVariantKey(),
                        v.getWeightBps(),
                        v.isControl(),
                        v.getPayload() == null ? Map.of() : Map.copyOf(v.getPayload())
                ))
                .toList();
        List<TargetingEngine.RuleSnapshot> rules = experiment.getTargetingRules().stream()
                .map(r -> new TargetingEngine.RuleSnapshot(r.getAttribute(), r.getOperator(), List.copyOf(r.getValues())))
                .toList();
        Map<String, String> overrides = new LinkedHashMap<>();
        for (UserOverride override : experiment.getOverrides()) {
            overrides.put(override.getUserId(), override.getVariantKey());
        }
        return new EvaluationEngine.ExperimentSnapshot(
                experiment.getExperimentKey(),
                experiment.getStatus(),
                experiment.getRolloutBps(),
                experiment.getSalt(),
                experiment.getDefaultVariantKey(),
                variants,
                rules,
                Map.copyOf(overrides)
        );
    }

    public static Map<String, Object> toAuditState(Experiment experiment) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("key", experiment.getExperimentKey());
        state.put("name", experiment.getName());
        state.put("description", experiment.getDescription());
        state.put("type", experiment.getType().name());
        state.put("status", experiment.getStatus().name());
        state.put("rolloutPercentage", experiment.getRolloutBps() / 100.0);
        state.put("salt", experiment.getSalt());
        state.put("defaultVariantKey", experiment.getDefaultVariantKey());
        state.put("variants", experiment.getVariants().stream().map(ExperimentMapper::variantState).toList());
        state.put("targetingRules", experiment.getTargetingRules().stream().map(ExperimentMapper::ruleState).toList());
        return state;
    }

    public static Map<String, Object> toResponse(Experiment experiment) {
        Map<String, Object> body = toAuditState(experiment);
        body.put("id", experiment.getId().toString());
        body.put("version", experiment.getVersion());
        body.put("createdAt", experiment.getCreatedAt().toString());
        body.put("updatedAt", experiment.getUpdatedAt().toString());
        body.put("overrides", experiment.getOverrides().stream().map(o -> Map.of(
                "userId", o.getUserId(),
                "variantKey", o.getVariantKey()
        )).toList());
        return body;
    }

    private static Map<String, Object> variantState(Variant variant) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("key", variant.getVariantKey());
        map.put("name", variant.getName());
        map.put("weight", variant.getWeightBps() / 100.0);
        map.put("control", variant.isControl());
        map.put("payload", variant.getPayload());
        return map;
    }

    private static Map<String, Object> ruleState(TargetingRule rule) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("attribute", rule.getAttribute());
        map.put("operator", rule.getOperator().name());
        map.put("values", rule.getValues());
        return map;
    }
}
