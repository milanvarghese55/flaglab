package dev.flaglab.repository;

import dev.flaglab.domain.UserOverride;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserOverrideRepository extends JpaRepository<UserOverride, UUID> {

    Optional<UserOverride> findByExperimentIdAndUserId(UUID experimentId, String userId);

    void deleteByExperimentIdAndUserId(UUID experimentId, String userId);
}
