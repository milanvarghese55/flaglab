package dev.flaglab.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "targeting_rules")
public class TargetingRule {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "experiment_id", nullable = false)
    private Experiment experiment;

    @Column(nullable = false, length = 128)
    private String attribute;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RuleOperator operator;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "values_json", nullable = false, columnDefinition = "jsonb")
    private List<String> values;

    @Column(nullable = false)
    private int priority;

    protected TargetingRule() {
    }

    public TargetingRule(UUID id, String attribute, RuleOperator operator, List<String> values, int priority) {
        this.id = id;
        this.attribute = attribute;
        this.operator = operator;
        this.values = values;
        this.priority = priority;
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

    public String getAttribute() {
        return attribute;
    }

    public RuleOperator getOperator() {
        return operator;
    }

    public List<String> getValues() {
        return values;
    }

    public int getPriority() {
        return priority;
    }
}
