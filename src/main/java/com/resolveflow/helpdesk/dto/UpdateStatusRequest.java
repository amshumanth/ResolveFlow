package com.resolveflow.helpdesk.dto;

import com.resolveflow.helpdesk.entity.TicketStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateStatusRequest(
        @NotNull(message = "Target status is required")
        TicketStatus status,

        @Size(max = 500)
        String note
) {}
