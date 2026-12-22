package com.resolveflow.helpdesk.dto;

import java.time.LocalDateTime;

public record TicketAuditLogDto(
        Long id,
        Long actorId,
        String actorName,
        String actorRole,
        String actionType,
        String oldValue,
        String newValue,
        LocalDateTime createdAt
) {}
