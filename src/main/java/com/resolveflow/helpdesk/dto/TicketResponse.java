package com.resolveflow.helpdesk.dto;

import com.resolveflow.helpdesk.entity.Priority;
import com.resolveflow.helpdesk.entity.TicketStatus;

import java.time.LocalDateTime;

public record TicketResponse(
        Long id,
        String ticketCode,
        String title,
        String description,
        Priority priority,
        TicketStatus status,
        Long categoryId,
        String categoryName,
        Long requesterId,
        String requesterName,
        String requesterEmail,
        String requesterDepartment,
        Long assigneeId,
        String assigneeName,
        String assigneeEmail,
        LocalDateTime slaDueAt,
        LocalDateTime pausedAt,
        Long totalPausedMinutes,
        Boolean isEscalated,
        String escalationReason,
        LocalDateTime escalatedAt,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt
) {}
