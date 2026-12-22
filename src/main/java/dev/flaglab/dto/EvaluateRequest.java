package dev.flaglab.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record EvaluateRequest(
        @NotBlank String experimentKey,
        @NotBlank String userId,
        Map<String, Object> attributes
) {
}
