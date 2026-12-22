package dev.flaglab.dto;

import dev.flaglab.domain.ExperimentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

public record ExperimentUpsertRequest(
        @NotBlank
        @Pattern(regexp = "^[a-zA-Z0-9][a-zA-Z0-9._-]{1,126}$", message = "key must be 2-127 chars of letters, digits, '.', '_' or '-'")
        String key,
        @NotBlank String name,
        String description,
        @NotNull ExperimentType type,
        @NotNull @Min(0) @Max(100) Integer rolloutPercentage,
        String salt,
        String defaultVariantKey,
        @NotEmpty @Valid List<VariantRequest> variants,
        @Valid List<TargetingRuleRequest> targetingRules
) {
}
