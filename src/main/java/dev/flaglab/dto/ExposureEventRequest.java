package dev.flaglab.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record ExposureEventRequest(
        String eventId,
        @NotBlank String experimentKey,
        @NotBlank String userId,
        @NotBlank String variantKey,
        Instant occurredAt
) {
}
