package com.resolveflow.helpdesk.dto;

import jakarta.validation.constraints.NotNull;

public record AssignTicketRequest(
        @NotNull(message = "Assignee ID is required")
        Long assigneeId
) {}
