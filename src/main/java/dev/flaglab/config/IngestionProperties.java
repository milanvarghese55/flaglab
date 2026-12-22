package dev.flaglab.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "flaglab.ingestion")
public record IngestionProperties(
        int queueCapacity,
        int batchSize,
        long flushIntervalMs
) {
    public IngestionProperties {
        if (queueCapacity <= 0) {
            queueCapacity = 50_000;
        }
        if (batchSize <= 0) {
            batchSize = 500;
        }
        if (flushIntervalMs <= 0) {
            flushIntervalMs = 250;
        }
    }
}
