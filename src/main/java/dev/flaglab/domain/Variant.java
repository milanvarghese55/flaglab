package dev.flaglab.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "variants")
public class Variant {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "experiment_id", nullable = false)
    private Experiment experiment;

    @Column(name = "variant_key", nullable = false, length = 64)
    private String variantKey;

    @Column(nullable = false, length = 256)
    private String name;

    @Column(name = "weight_bps", nullable = false)
    private int weightBps;

    @Column(name = "is_control", nullable = false)
    private boolean control;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_json", columnDefinition = "jsonb")
    private Map<String, Object> payload;

    protected Variant() {
    }

    public Variant(UUID id, String variantKey, String name, int weightBps, boolean control, Map<String, Object> payload) {
        this.id = id;
        this.variantKey = variantKey;
        this.name = name;
        this.weightBps = weightBps;
        this.control = control;
        this.payload = payload;
    }

    public UUID getId() {
        return id;
    }

    public Experiment getExperiment() {
        return experiment;
    }

    public void setExperiment(Experiment experiment) {
        this.experiment = experiment;
    }

    public String getVariantKey() {
        return variantKey;
    }

    public String getName() {
        return name;
    }

    public int getWeightBps() {
        return weightBps;
    }

    public boolean isControl() {
        return control;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }
}
