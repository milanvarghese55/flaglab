package dev.flaglab.service;

import dev.flaglab.domain.AuditLog;
import dev.flaglab.domain.Experiment;
import dev.flaglab.domain.ExperimentStatus;
import dev.flaglab.domain.TargetingRule;
import dev.flaglab.domain.UserOverride;
import dev.flaglab.domain.Variant;
import dev.flaglab.dto.ExperimentUpsertRequest;
import dev.flaglab.dto.OverrideRequest;
import dev.flaglab.dto.TargetingRuleRequest;
import dev.flaglab.dto.VariantRequest;
import dev.flaglab.exception.ApiException;
import dev.flaglab.repository.AuditLogRepository;
import dev.flaglab.repository.ExperimentRepository;
import dev.flaglab.repository.UserOverrideRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ExperimentService {

    private final ExperimentRepository experimentRepository;
    private final UserOverrideRepository overrideRepository;
    private final AuditLogRepository auditLogRepository;
    private final ExperimentCache experimentCache;

    public ExperimentService(
            ExperimentRepository experimentRepository,
            UserOverrideRepository overrideRepository,
            AuditLogRepository auditLogRepository,
            ExperimentCache experimentCache
    ) {
        this.experimentRepository = experimentRepository;
        this.overrideRepository = overrideRepository;
        this.auditLogRepository = auditLogRepository;
        this.experimentCache = experimentCache;
    }

    @Transactional
    public Map<String, Object> create(ExperimentUpsertRequest request, String actor) {
        if (experimentRepository.existsByExperimentKey(request.key())) {
            throw new ApiException(HttpStatus.CONFLICT, "Experiment key already exists: " + request.key());
        }
        validateDefinition(request);
        Instant now = Instant.now();
        Experiment experiment = new Experiment(UUID.randomUUID(), request.key());
        applyDefinition(experiment, request);
        experiment.setStatus(ExperimentStatus.DRAFT);
        experiment.setCreatedAt(now);
        experiment.setUpdatedAt(now);
        experimentRepository.save(experiment);
        writeAudit(experiment, "CREATE", actor, null, ExperimentMapper.toAuditState(experiment));
        experimentCache.evict(experiment.getExperimentKey());
        return ExperimentMapper.toResponse(reload(experiment.getExperimentKey()));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        return experimentRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(ExperimentMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(String key) {
        return ExperimentMapper.toResponse(reload(key));
    }

    @Transactional
    public Map<String, Object> update(String key, ExperimentUpsertRequest request, String actor) {
        Experiment experiment = reload(key);
        if (experiment.getStatus() == ExperimentStatus.CONCLUDED) {
            throw new ApiException(HttpStatus.CONFLICT, "Concluded experiments cannot be updated");
        }
        if (!key.equals(request.key())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Experiment key cannot be changed");
        }
        validateDefinition(request);
        Map<String, Object> before = ExperimentMapper.toAuditState(experiment);
        applyDefinition(experiment, request);
        experiment.setUpdatedAt(Instant.now());
        experimentRepository.save(experiment);
        Experiment reloaded = reload(key);
        writeAudit(reloaded, "UPDATE", actor, before, ExperimentMapper.toAuditState(reloaded));
        experimentCache.evict(key);
        return ExperimentMapper.toResponse(reloaded);
    }

    @Transactional
    public Map<String, Object> start(String key, String actor) {
        return transition(key, actor, "START", ExperimentStatus.DRAFT, ExperimentStatus.RUNNING);
    }

    @Transactional
    public Map<String, Object> pause(String key, String actor) {
        return transition(key, actor, "PAUSE", ExperimentStatus.RUNNING, ExperimentStatus.PAUSED);
    }

    @Transactional
    public Map<String, Object> resume(String key, String actor) {
        return transition(key, actor, "RESUME", ExperimentStatus.PAUSED, ExperimentStatus.RUNNING);
    }

    @Transactional
    public Map<String, Object> conclude(String key, String actor) {
        Experiment experiment = reload(key);
        if (experiment.getStatus() != ExperimentStatus.RUNNING && experiment.getStatus() != ExperimentStatus.PAUSED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only running or paused experiments can be concluded");
        }
        Map<String, Object> before = ExperimentMapper.toAuditState(experiment);
        experiment.setStatus(ExperimentStatus.CONCLUDED);
        experiment.setUpdatedAt(Instant.now());
        experimentRepository.save(experiment);
        Experiment reloaded = reload(key);
        writeAudit(reloaded, "CONCLUDE", actor, before, ExperimentMapper.toAuditState(reloaded));
        experimentCache.evict(key);
        return ExperimentMapper.toResponse(reloaded);
    }

    @Transactional
    public Map<String, Object> upsertOverride(String key, OverrideRequest request, String actor) {
        Experiment experiment = reload(key);
        boolean known = experiment.getVariants().stream().anyMatch(v -> v.getVariantKey().equals(request.variantKey()));
        if (!known) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown variant: " + request.variantKey());
        }
        Map<String, Object> before = ExperimentMapper.toAuditState(experiment);
        overrideRepository.findByExperimentIdAndUserId(experiment.getId(), request.userId())
                .ifPresentOrElse(
                        existing -> existing.setVariantKey(request.variantKey()),
                        () -> overrideRepository.save(new UserOverride(
                                UUID.randomUUID(),
                                experiment,
                                request.userId(),
                                request.variantKey(),
                                Instant.now()
                        ))
                );
        experiment.setUpdatedAt(Instant.now());
        experimentRepository.save(experiment);
        Experiment reloaded = reload(key);
        writeAudit(reloaded, "OVERRIDE_UPSERT", actor, before, ExperimentMapper.toAuditState(reloaded));
        experimentCache.evict(key);
        return ExperimentMapper.toResponse(reloaded);
    }

    @Transactional
    public Map<String, Object> deleteOverride(String key, String userId, String actor) {
        Experiment experiment = reload(key);
        Map<String, Object> before = ExperimentMapper.toAuditState(experiment);
        overrideRepository.deleteByExperimentIdAndUserId(experiment.getId(), userId);
        experiment.setUpdatedAt(Instant.now());
        experimentRepository.save(experiment);
        Experiment reloaded = reload(key);
        writeAudit(reloaded, "OVERRIDE_DELETE", actor, before, ExperimentMapper.toAuditState(reloaded));
        experimentCache.evict(key);
        return ExperimentMapper.toResponse(reloaded);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> audit(String key) {
        reload(key);
        return auditLogRepository.findByExperimentKeyOrderByCreatedAtDesc(key).stream()
                .map(this::auditResponse)
                .toList();
    }

    private Map<String, Object> transition(
            String key,
            String actor,
            String action,
            ExperimentStatus from,
            ExperimentStatus to
    ) {
        Experiment experiment = reload(key);
        if (experiment.getStatus() != from) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot " + action.toLowerCase() + " experiment in status " + experiment.getStatus());
        }
        Map<String, Object> before = ExperimentMapper.toAuditState(experiment);
        experiment.setStatus(to);
        experiment.setUpdatedAt(Instant.now());
        experimentRepository.save(experiment);
        Experiment reloaded = reload(key);
        writeAudit(reloaded, action, actor, before, ExperimentMapper.toAuditState(reloaded));
        experimentCache.evict(key);
        return ExperimentMapper.toResponse(reloaded);
    }

    private void applyDefinition(Experiment experiment, ExperimentUpsertRequest request) {
        experiment.setName(request.name());
        experiment.setDescription(request.description());
        experiment.setType(request.type());
        experiment.setRolloutBps(request.rolloutPercentage() * 100);
        experiment.setSalt(request.salt() == null || request.salt().isBlank() ? "default" : request.salt());

        // Flush orphan deletes before inserting replacements with the same variant keys.
        experiment.getVariants().clear();
        experiment.getTargetingRules().clear();
        experimentRepository.flush();

        List<Variant> variants = new ArrayList<>();
        String controlKey = null;
        for (VariantRequest variantRequest : request.variants()) {
            Variant variant = new Variant(
                    UUID.randomUUID(),
                    variantRequest.key(),
                    variantRequest.name(),
                    variantRequest.weight() * 100,
                    variantRequest.control(),
                    variantRequest.payload()
            );
            variants.add(variant);
            if (variantRequest.control()) {
                controlKey = variantRequest.key();
            }
        }
        experiment.replaceVariants(variants);

        String defaultKey = request.defaultVariantKey() == null || request.defaultVariantKey().isBlank()
                ? controlKey
                : request.defaultVariantKey();
        experiment.setDefaultVariantKey(defaultKey);

        List<TargetingRule> rules = new ArrayList<>();
        List<TargetingRuleRequest> requested = request.targetingRules() == null ? List.of() : request.targetingRules();
        int priority = 0;
        for (TargetingRuleRequest ruleRequest : requested) {
            rules.add(new TargetingRule(
                    UUID.randomUUID(),
                    ruleRequest.attribute(),
                    ruleRequest.operator(),
                    ruleRequest.values() == null ? List.of() : List.copyOf(ruleRequest.values()),
                    priority++
            ));
        }
        experiment.replaceTargetingRules(rules);
    }

    private void validateDefinition(ExperimentUpsertRequest request) {
        Set<String> keys = new HashSet<>();
        int weightSum = 0;
        int controlCount = 0;
        for (VariantRequest variant : request.variants()) {
            if (!keys.add(variant.key())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Duplicate variant key: " + variant.key());
            }
            weightSum += variant.weight();
            if (variant.control()) {
                controlCount++;
            }
        }
        if (weightSum != 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Variant weights must sum to 100");
        }
        if (controlCount != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Exactly one control variant is required");
        }
        if (request.defaultVariantKey() != null && !request.defaultVariantKey().isBlank()
                && !keys.contains(request.defaultVariantKey())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "defaultVariantKey must match a variant");
        }
        if (request.targetingRules() != null) {
            for (TargetingRuleRequest rule : request.targetingRules()) {
                switch (rule.operator()) {
                    case EXISTS, NOT_EXISTS -> {
                    }
                    default -> {
                        if (rule.values() == null || rule.values().isEmpty()) {
                            throw new ApiException(HttpStatus.BAD_REQUEST, "Rule values are required for " + rule.operator());
                        }
                    }
                }
            }
        }
    }

    private Experiment reload(String key) {
        return experimentRepository.findByExperimentKey(key)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Experiment not found: " + key));
    }

    private void writeAudit(Experiment experiment, String action, String actor, Map<String, Object> before, Map<String, Object> after) {
        auditLogRepository.save(new AuditLog(
                UUID.randomUUID(),
                experiment.getId(),
                experiment.getExperimentKey(),
                action,
                actor == null || actor.isBlank() ? "system" : actor,
                before,
                after,
                Instant.now()
        ));
    }

    private Map<String, Object> auditResponse(AuditLog log) {
        return Map.of(
                "id", log.getId().toString(),
                "experimentKey", log.getExperimentKey(),
                "action", log.getAction(),
                "actor", log.getActor(),
                "beforeState", log.getBeforeState() == null ? Map.of() : log.getBeforeState(),
                "afterState", log.getAfterState() == null ? Map.of() : log.getAfterState(),
                "createdAt", log.getCreatedAt().toString()
        );
    }
}
