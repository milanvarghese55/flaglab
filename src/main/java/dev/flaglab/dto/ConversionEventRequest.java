package dev.flaglab.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record ConversionEventRequest(
        String eventId,
        @NotBlank String experimentKey,
        @NotBlank String userId,
        String metricKey,
        Instant occurredAt
) {
}
