package dev.flaglab.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record VariantRequest(
        @NotBlank String key,
        @NotBlank String name,
        @NotNull @Min(0) @Max(100) Integer weight,
        boolean control,
        Map<String, Object> payload
) {
}
