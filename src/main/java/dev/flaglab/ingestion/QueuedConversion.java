package dev.flaglab.ingestion;

import java.time.Instant;
import java.util.UUID;

public record QueuedConversion(
        UUID id,
        String eventId,
        String experimentKey,
        String userId,
        String metricKey,
        Instant occurredAt,
        Instant ingestedAt
) {
}
