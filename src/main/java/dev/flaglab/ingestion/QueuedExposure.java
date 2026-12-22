package dev.flaglab.ingestion;

import java.time.Instant;
import java.util.UUID;

public record QueuedExposure(
        UUID id,
        String eventId,
        String experimentKey,
        String userId,
        String variantKey,
        Instant occurredAt,
        Instant ingestedAt
) {
}
