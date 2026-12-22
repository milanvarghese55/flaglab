package dev.flaglab.controller;

import dev.flaglab.dto.ExperimentUpsertRequest;
import dev.flaglab.dto.OverrideRequest;
import dev.flaglab.service.ExperimentService;
import dev.flaglab.service.ResultsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/v1/experiments", "/api/v1/flags"})
@Tag(name = "Experiments")
public class ExperimentController {

    private final ExperimentService experimentService;
    private final ResultsService resultsService;

    public ExperimentController(ExperimentService experimentService, ResultsService resultsService) {
        this.experimentService = experimentService;
        this.resultsService = resultsService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a draft experiment or feature flag")
    public Map<String, Object> create(
            @Valid @RequestBody ExperimentUpsertRequest request,
            @RequestHeader(value = "X-Actor", required = false) String actor
    ) {
        return experimentService.create(request, actor);
    }

    @GetMapping
    @Operation(summary = "List experiments")
    public List<Map<String, Object>> list() {
        return experimentService.list();
    }

    @GetMapping("/{key}")
    public Map<String, Object> get(@PathVariable String key) {
        return experimentService.get(key);
    }

    @PutMapping("/{key}")
    public Map<String, Object> update(
            @PathVariable String key,
            @Valid @RequestBody ExperimentUpsertRequest request,
            @RequestHeader(value = "X-Actor", required = false) String actor
    ) {
        return experimentService.update(key, request, actor);
    }

    @PostMapping("/{key}/start")
    public Map<String, Object> start(
            @PathVariable String key,
            @RequestHeader(value = "X-Actor", required = false) String actor
    ) {
        return experimentService.start(key, actor);
    }

    @PostMapping("/{key}/pause")
    public Map<String, Object> pause(
            @PathVariable String key,
            @RequestHeader(value = "X-Actor", required = false) String actor
    ) {
        return experimentService.pause(key, actor);
    }

    @PostMapping("/{key}/resume")
    public Map<String, Object> resume(
            @PathVariable String key,
            @RequestHeader(value = "X-Actor", required = false) String actor
    ) {
        return experimentService.resume(key, actor);
    }

    @PostMapping("/{key}/conclude")
    public Map<String, Object> conclude(
            @PathVariable String key,
            @RequestHeader(value = "X-Actor", required = false) String actor
    ) {
        return experimentService.conclude(key, actor);
    }

    @PostMapping("/{key}/overrides")
    public Map<String, Object> upsertOverride(
            @PathVariable String key,
            @Valid @RequestBody OverrideRequest request,
            @RequestHeader(value = "X-Actor", required = false) String actor
    ) {
        return experimentService.upsertOverride(key, request, actor);
    }

    @DeleteMapping("/{key}/overrides/{userId}")
    public Map<String, Object> deleteOverride(
            @PathVariable String key,
            @PathVariable String userId,
            @RequestHeader(value = "X-Actor", required = false) String actor
    ) {
        return experimentService.deleteOverride(key, userId, actor);
    }

    @GetMapping("/{key}/audit")
    public List<Map<String, Object>> audit(@PathVariable String key) {
        return experimentService.audit(key);
    }

    @GetMapping("/{key}/results")
    public Map<String, Object> results(
            @PathVariable String key,
            @RequestParam(value = "metricKey", required = false) String metricKey
    ) {
        return resultsService.results(key, metricKey);
    }
}
