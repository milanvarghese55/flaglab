package dev.flaglab.controller;

import dev.flaglab.dto.BatchEvaluateRequest;
import dev.flaglab.dto.EvaluateRequest;
import dev.flaglab.service.EvaluationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/evaluate")
@Tag(name = "Evaluation")
public class EvaluationController {

    private final EvaluationService evaluationService;

    public EvaluationController(EvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @PostMapping
    public Map<String, Object> evaluate(@Valid @RequestBody EvaluateRequest request) {
        return evaluationService.evaluate(request);
    }

    @PostMapping("/batch")
    public Map<String, Object> evaluateBatch(@Valid @RequestBody BatchEvaluateRequest request) {
        List<Map<String, Object>> results = evaluationService.evaluateBatch(request.requests());
        return Map.of("results", results);
    }
}
