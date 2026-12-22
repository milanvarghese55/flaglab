package dev.flaglab.ingestion;

import dev.flaglab.config.IngestionProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class EventIngestionPipeline {

    private static final Logger log = LoggerFactory.getLogger(EventIngestionPipeline.class);

    private static final String INSERT_EXPOSURE = """
            INSERT INTO exposure_events (id, event_id, experiment_key, user_id, variant_key, occurred_at, ingested_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private static final String INSERT_CONVERSION = """
            INSERT INTO conversion_events (id, event_id, experiment_key, user_id, metric_key, occurred_at, ingested_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private final JdbcTemplate jdbcTemplate;
    private final IngestionProperties properties;
    private final BlockingQueue<QueuedExposure> exposures;
    private final BlockingQueue<QueuedConversion> conversions;
    private final AtomicBoolean flushing = new AtomicBoolean(false);

    private final Counter acceptedExposures;
    private final Counter acceptedConversions;
    private final Counter rejected;
    private final Counter flushedExposures;
    private final Counter flushedConversions;
    private final Counter duplicateExposures;
    private final Counter duplicateConversions;

    public EventIngestionPipeline(JdbcTemplate jdbcTemplate, IngestionProperties properties, MeterRegistry meterRegistry) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.exposures = new ArrayBlockingQueue<>(properties.queueCapacity());
        this.conversions = new ArrayBlockingQueue<>(properties.queueCapacity());
        this.acceptedExposures = meterRegistry.counter("flaglab.events.accepted", "type", "exposure");
        this.acceptedConversions = meterRegistry.counter("flaglab.events.accepted", "type", "conversion");
        this.rejected = meterRegistry.counter("flaglab.events.rejected");
        this.flushedExposures = meterRegistry.counter("flaglab.events.flushed", "type", "exposure");
        this.flushedConversions = meterRegistry.counter("flaglab.events.flushed", "type", "conversion");
        this.duplicateExposures = meterRegistry.counter("flaglab.events.duplicates", "type", "exposure");
        this.duplicateConversions = meterRegistry.counter("flaglab.events.duplicates", "type", "conversion");
        meterRegistry.gauge("flaglab.events.queue.depth", exposures, q -> exposures.size() + conversions.size());
    }

    public boolean enqueueExposure(QueuedExposure event) {
        boolean accepted = exposures.offer(event);
        if (!accepted) {
            rejected.increment();
            return false;
        }
        acceptedExposures.increment();
        if (exposures.size() >= properties.batchSize()) {
            flush();
        }
        return true;
    }

    public boolean enqueueConversion(QueuedConversion event) {
        boolean accepted = conversions.offer(event);
        if (!accepted) {
            rejected.increment();
            return false;
        }
        acceptedConversions.increment();
        if (conversions.size() >= properties.batchSize()) {
            flush();
        }
        return true;
    }

    @Scheduled(fixedDelayString = "${flaglab.ingestion.flush-interval-ms:250}")
    public void scheduledFlush() {
        flush();
    }

    public synchronized void flush() {
        if (!flushing.compareAndSet(false, true)) {
            return;
        }
        try {
            flushExposures();
            flushConversions();
        } finally {
            flushing.set(false);
        }
    }

    @PreDestroy
    public void shutdown() {
        log.info("Flushing remaining ingestion buffers before shutdown");
        flush();
        flush();
    }

    public int exposureQueueDepth() {
        return exposures.size();
    }

    public int conversionQueueDepth() {
        return conversions.size();
    }

    private void flushExposures() {
        List<QueuedExposure> batch = drain(exposures);
        if (batch.isEmpty()) {
            return;
        }
        int[][] counts = jdbcTemplate.batchUpdate(INSERT_EXPOSURE, batch, batch.size(), (ps, event) -> {
            ps.setObject(1, event.id());
            ps.setString(2, event.eventId());
            ps.setString(3, event.experimentKey());
            ps.setString(4, event.userId());
            ps.setString(5, event.variantKey());
            ps.setTimestamp(6, Timestamp.from(event.occurredAt()));
            ps.setTimestamp(7, Timestamp.from(event.ingestedAt()));
        });
        tally(counts, batch.size(), flushedExposures, duplicateExposures);
    }

    private void flushConversions() {
        List<QueuedConversion> batch = drain(conversions);
        if (batch.isEmpty()) {
            return;
        }
        int[][] counts = jdbcTemplate.batchUpdate(INSERT_CONVERSION, batch, batch.size(), (ps, event) -> {
            ps.setObject(1, event.id());
            ps.setString(2, event.eventId());
            ps.setString(3, event.experimentKey());
            ps.setString(4, event.userId());
            ps.setString(5, event.metricKey());
            ps.setTimestamp(6, Timestamp.from(event.occurredAt()));
            ps.setTimestamp(7, Timestamp.from(event.ingestedAt()));
        });
        tally(counts, batch.size(), flushedConversions, duplicateConversions);
    }

    private <T> List<T> drain(BlockingQueue<T> queue) {
        List<T> batch = new ArrayList<>(properties.batchSize());
        queue.drainTo(batch, Math.max(properties.batchSize() * 4, properties.batchSize()));
        return batch;
    }

    private static void tally(int[][] counts, int attempted, Counter flushed, Counter duplicates) {
        int inserted = 0;
        for (int[] batch : counts) {
            for (int count : batch) {
                if (count > 0) {
                    inserted += count;
                } else if (count == java.sql.Statement.SUCCESS_NO_INFO) {
                    inserted += 1;
                }
            }
        }
        flushed.increment(inserted);
        int dupes = Math.max(0, attempted - inserted);
        if (dupes > 0) {
            duplicates.increment(dupes);
        }
    }
}
