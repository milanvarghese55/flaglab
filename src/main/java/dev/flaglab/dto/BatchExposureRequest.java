package dev.flaglab.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BatchExposureRequest(
        @NotEmpty @Valid List<ExposureEventRequest> events
) {
}
