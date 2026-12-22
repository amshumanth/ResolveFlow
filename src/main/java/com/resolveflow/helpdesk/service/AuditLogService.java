package com.resolveflow.helpdesk.service;

import com.resolveflow.helpdesk.entity.Ticket;
import com.resolveflow.helpdesk.entity.TicketAuditLog;
import com.resolveflow.helpdesk.entity.User;
import com.resolveflow.helpdesk.repository.TicketAuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Persists immutable audit trail entries for all ticket lifecycle, assignment,
 * SLA pause/resume, and escalation events.
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final TicketAuditLogRepository auditLogRepository;

    public TicketAuditLog record(
            Ticket ticket,
            User actor,
            String actionType,
            String oldValue,
            String newValue
    ) {
        TicketAuditLog entry = TicketAuditLog.builder()
                .ticket(ticket)
                .actor(actor)
                .actionType(actionType)
                .oldValue(truncate(oldValue))
                .newValue(truncate(newValue))
                .createdAt(LocalDateTime.now())
                .build();
        return auditLogRepository.save(entry);
    }

    private String truncate(String value) {
        if (value == null || value.length() <= 255) {
            return value;
        }
        return value.substring(0, 252) + "...";
    }
}
