package dev.flaglab.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "experiments")
public class Experiment {

    @Id
    private UUID id;

    @Column(name = "experiment_key", nullable = false, unique = true, length = 128)
    private String experimentKey;

    @Column(nullable = false, length = 256)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "experiment_type", nullable = false, length = 32)
    private ExperimentType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ExperimentStatus status;

    @Column(name = "rollout_bps", nullable = false)
    private int rolloutBps;

    @Column(nullable = false, length = 128)
    private String salt;

    @Column(name = "default_variant_key", nullable = false, length = 64)
    private String defaultVariantKey;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "experiment", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("variantKey ASC")
    private Set<Variant> variants = new LinkedHashSet<>();

    @OneToMany(mappedBy = "experiment", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("priority ASC")
    private Set<TargetingRule> targetingRules = new LinkedHashSet<>();

    @OneToMany(mappedBy = "experiment", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private Set<UserOverride> overrides = new LinkedHashSet<>();

    protected Experiment() {
    }

    public Experiment(UUID id, String experimentKey) {
        this.id = id;
        this.experimentKey = experimentKey;
    }

    public void replaceVariants(List<Variant> next) {
        variants.clear();
        for (Variant variant : next) {
            variant.setExperiment(this);
            variants.add(variant);
        }
    }

    public void replaceTargetingRules(List<TargetingRule> next) {
        targetingRules.clear();
        for (TargetingRule rule : next) {
            rule.setExperiment(this);
            targetingRules.add(rule);
        }
    }

    public UUID getId() {
        return id;
    }

    public String getExperimentKey() {
        return experimentKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public ExperimentType getType() {
        return type;
    }

    public void setType(ExperimentType type) {
        this.type = type;
    }

    public ExperimentStatus getStatus() {
        return status;
    }

    public void setStatus(ExperimentStatus status) {
        this.status = status;
    }

    public int getRolloutBps() {
        return rolloutBps;
    }

    public void setRolloutBps(int rolloutBps) {
        this.rolloutBps = rolloutBps;
    }

    public String getSalt() {
        return salt;
    }

    public void setSalt(String salt) {
        this.salt = salt;
    }

    public String getDefaultVariantKey() {
        return defaultVariantKey;
    }

    public void setDefaultVariantKey(String defaultVariantKey) {
        this.defaultVariantKey = defaultVariantKey;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Set<Variant> getVariants() {
        return variants;
    }

    public Set<TargetingRule> getTargetingRules() {
        return targetingRules;
    }

    public Set<UserOverride> getOverrides() {
        return overrides;
    }
}
