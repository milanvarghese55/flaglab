package dev.flaglab.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_overrides")
public class UserOverride {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "experiment_id", nullable = false)
    private Experiment experiment;

    @Column(name = "user_id", nullable = false, length = 256)
    private String userId;

    @Column(name = "variant_key", nullable = false, length = 64)
    private String variantKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected UserOverride() {
    }

    public UserOverride(UUID id, Experiment experiment, String userId, String variantKey, Instant createdAt) {
        this.id = id;
        this.experiment = experiment;
        this.userId = userId;
        this.variantKey = variantKey;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public Experiment getExperiment() {
        return experiment;
    }

    public String getUserId() {
        return userId;
    }

    public String getVariantKey() {
        return variantKey;
    }

    public void setVariantKey(String variantKey) {
        this.variantKey = variantKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
