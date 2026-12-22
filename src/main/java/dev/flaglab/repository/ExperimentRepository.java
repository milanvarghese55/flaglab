package dev.flaglab.repository;

import dev.flaglab.domain.Experiment;
import dev.flaglab.domain.ExperimentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExperimentRepository extends JpaRepository<Experiment, UUID> {

    boolean existsByExperimentKey(String experimentKey);

    @EntityGraph(attributePaths = {"variants", "targetingRules", "overrides"})
    Optional<Experiment> findByExperimentKey(String experimentKey);

    @EntityGraph(attributePaths = {"variants", "targetingRules"})
    List<Experiment> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"variants", "targetingRules", "overrides"})
    @Query("select e from Experiment e where e.status = :status")
    List<Experiment> findAllByStatus(ExperimentStatus status);
}
