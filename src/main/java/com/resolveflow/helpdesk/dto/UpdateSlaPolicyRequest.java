package com.resolveflow.helpdesk.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateSlaPolicyRequest(
        @NotNull(message = "Response time minutes is required")
        @Min(value = 1, message = "Response time must be at least 1 minute")
        Integer responseTimeMinutes,

        @NotNull(message = "Resolution time minutes is required")
        @Min(value = 1, message = "Resolution time must be at least 1 minute")
        Integer resolutionTimeMinutes
) {}
