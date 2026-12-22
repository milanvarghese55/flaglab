package dev.flaglab.service;

import dev.flaglab.dto.ConversionEventRequest;
import dev.flaglab.dto.ExposureEventRequest;
import dev.flaglab.exception.ApiException;
import dev.flaglab.ingestion.EventIngestionPipeline;
import dev.flaglab.ingestion.QueuedConversion;
import dev.flaglab.ingestion.QueuedExposure;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class EventIngestionService {

    private final EventIngestionPipeline pipeline;

    public EventIngestionService(EventIngestionPipeline pipeline) {
        this.pipeline = pipeline;
    }

    public Map<String, Object> ingestExposure(ExposureEventRequest request) {
        QueuedExposure event = toExposure(request);
        if (!pipeline.enqueueExposure(event)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Exposure ingestion buffer is full");
        }
        return Map.of("accepted", true, "eventId", event.eventId());
    }

    public Map<String, Object> ingestConversion(ConversionEventRequest request) {
        QueuedConversion event = toConversion(request);
        if (!pipeline.enqueueConversion(event)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Conversion ingestion buffer is full");
        }
        return Map.of("accepted", true, "eventId", event.eventId());
    }

    public Map<String, Object> ingestExposures(List<ExposureEventRequest> requests) {
        List<String> ids = new ArrayList<>();
        int rejected = 0;
        for (ExposureEventRequest request : requests) {
            QueuedExposure event = toExposure(request);
            if (pipeline.enqueueExposure(event)) {
                ids.add(event.eventId());
            } else {
                rejected++;
            }
        }
        if (rejected > 0 && ids.isEmpty()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Exposure ingestion buffer is full");
        }
        return Map.of("accepted", ids.size(), "rejected", rejected, "eventIds", ids);
    }

    public Map<String, Object> ingestConversions(List<ConversionEventRequest> requests) {
        List<String> ids = new ArrayList<>();
        int rejected = 0;
        for (ConversionEventRequest request : requests) {
            QueuedConversion event = toConversion(request);
            if (pipeline.enqueueConversion(event)) {
                ids.add(event.eventId());
            } else {
                rejected++;
            }
        }
        if (rejected > 0 && ids.isEmpty()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Conversion ingestion buffer is full");
        }
        return Map.of("accepted", ids.size(), "rejected", rejected, "eventIds", ids);
    }

    public void flush() {
        pipeline.flush();
    }

    private static QueuedExposure toExposure(ExposureEventRequest request) {
        Instant now = Instant.now();
        return new QueuedExposure(
                UUID.randomUUID(),
                eventId(request.eventId()),
                request.experimentKey(),
                request.userId(),
                request.variantKey(),
                request.occurredAt() == null ? now : request.occurredAt(),
                now
        );
    }

    private static QueuedConversion toConversion(ConversionEventRequest request) {
        Instant now = Instant.now();
        String metric = request.metricKey() == null || request.metricKey().isBlank() ? "conversion" : request.metricKey();
        return new QueuedConversion(
                UUID.randomUUID(),
                eventId(request.eventId()),
                request.experimentKey(),
                request.userId(),
                metric,
                request.occurredAt() == null ? now : request.occurredAt(),
                now
        );
    }

    private static String eventId(String provided) {
        return provided == null || provided.isBlank() ? UUID.randomUUID().toString() : provided;
    }
}
