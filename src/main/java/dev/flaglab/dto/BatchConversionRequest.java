package dev.flaglab.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BatchConversionRequest(
        @NotEmpty @Valid List<ConversionEventRequest> events
) {
}
