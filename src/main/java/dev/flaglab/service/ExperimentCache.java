package dev.flaglab.service;

import dev.flaglab.config.CacheConfig;
import dev.flaglab.domain.Experiment;
import dev.flaglab.engine.EvaluationEngine;
import dev.flaglab.exception.ApiException;
import dev.flaglab.repository.ExperimentRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExperimentCache {

    private final ExperimentRepository experimentRepository;

    public ExperimentCache(ExperimentRepository experimentRepository) {
        this.experimentRepository = experimentRepository;
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.EXPERIMENT_CACHE, key = "#experimentKey")
    public EvaluationEngine.ExperimentSnapshot getSnapshot(String experimentKey) {
        Experiment experiment = experimentRepository.findByExperimentKey(experimentKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Experiment not found: " + experimentKey));
        experiment.getVariants().size();
        experiment.getTargetingRules().size();
        experiment.getOverrides().size();
        return ExperimentMapper.toSnapshot(experiment);
    }

    @CacheEvict(cacheNames = CacheConfig.EXPERIMENT_CACHE, key = "#experimentKey")
    public void evict(String experimentKey) {
        // annotation-driven eviction
    }
}
