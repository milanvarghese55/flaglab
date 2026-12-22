package dev.flaglab.service;

import dev.flaglab.dto.EvaluateRequest;
import dev.flaglab.engine.EvaluationEngine;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class EvaluationService {

    private final ExperimentCache experimentCache;
    private final EvaluationEngine evaluationEngine;
    private final MeterRegistry meterRegistry;

    public EvaluationService(
            ExperimentCache experimentCache,
            EvaluationEngine evaluationEngine,
            MeterRegistry meterRegistry
    ) {
        this.experimentCache = experimentCache;
        this.evaluationEngine = evaluationEngine;
        this.meterRegistry = meterRegistry;
    }

    public Map<String, Object> evaluate(EvaluateRequest request) {
        EvaluationEngine.ExperimentSnapshot snapshot = experimentCache.getSnapshot(request.experimentKey());
        EvaluationEngine.EvaluationResult result = evaluationEngine.evaluate(snapshot, request.userId(), request.attributes());
        meterRegistry.counter("flaglab.evaluate.requests", "mode", "single").increment();
        return toResponse(result);
    }

    public List<Map<String, Object>> evaluateBatch(List<EvaluateRequest> requests) {
        meterRegistry.counter("flaglab.evaluate.requests", "mode", "batch").increment(requests.size());
        return requests.stream().map(this::evaluateWithoutCount).toList();
    }

    private Map<String, Object> evaluateWithoutCount(EvaluateRequest request) {
        EvaluationEngine.ExperimentSnapshot snapshot = experimentCache.getSnapshot(request.experimentKey());
        return toResponse(evaluationEngine.evaluate(snapshot, request.userId(), request.attributes()));
    }

    private static Map<String, Object> toResponse(EvaluationEngine.EvaluationResult result) {
        return Map.of(
                "experimentKey", result.experimentKey(),
                "userId", result.userId(),
                "inExperiment", result.inExperiment(),
                "variant", result.variant(),
                "payload", result.payload() == null ? Map.of() : result.payload(),
                "reason", result.reason().name()
        );
    }
}
