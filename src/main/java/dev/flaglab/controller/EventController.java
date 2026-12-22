package dev.flaglab.controller;

import dev.flaglab.dto.BatchConversionRequest;
import dev.flaglab.dto.BatchExposureRequest;
import dev.flaglab.dto.ConversionEventRequest;
import dev.flaglab.dto.ExposureEventRequest;
import dev.flaglab.service.EventIngestionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Events")
public class EventController {

    private final EventIngestionService eventIngestionService;

    public EventController(EventIngestionService eventIngestionService) {
        this.eventIngestionService = eventIngestionService;
    }

    @PostMapping("/exposures")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> exposure(@Valid @RequestBody ExposureEventRequest request) {
        return eventIngestionService.ingestExposure(request);
    }

    @PostMapping("/exposures/batch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> exposureBatch(@Valid @RequestBody BatchExposureRequest request) {
        return eventIngestionService.ingestExposures(request.events());
    }

    @PostMapping("/conversions")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> conversion(@Valid @RequestBody ConversionEventRequest request) {
        return eventIngestionService.ingestConversion(request);
    }

    @PostMapping("/conversions/batch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> conversionBatch(@Valid @RequestBody BatchConversionRequest request) {
        return eventIngestionService.ingestConversions(request.events());
    }
}
