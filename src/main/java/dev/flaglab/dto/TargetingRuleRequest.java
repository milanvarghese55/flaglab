package dev.flaglab.dto;

import dev.flaglab.domain.RuleOperator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record TargetingRuleRequest(
        @NotBlank String attribute,
        @NotNull RuleOperator operator,
        List<String> values
) {
}
