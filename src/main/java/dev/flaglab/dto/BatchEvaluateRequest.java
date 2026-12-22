package dev.flaglab.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BatchEvaluateRequest(
        @NotEmpty @Valid List<EvaluateRequest> requests
) {
}
