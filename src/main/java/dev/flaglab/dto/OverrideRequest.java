package dev.flaglab.dto;

import jakarta.validation.constraints.NotBlank;

public record OverrideRequest(
        @NotBlank String userId,
        @NotBlank String variantKey
) {
}
