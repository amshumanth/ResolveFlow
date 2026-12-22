package com.resolveflow.helpdesk.scheduler;

import com.resolveflow.helpdesk.entity.Ticket;
import com.resolveflow.helpdesk.entity.TicketStatus;
import com.resolveflow.helpdesk.repository.TicketRepository;
import com.resolveflow.helpdesk.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Background SLA Monitor running every 60 seconds to detect and escalate
 * active (non-paused) tickets whose SLA resolution deadline has elapsed.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlaEscalationScheduler {

    private static final List<TicketStatus> MONITORED_STATUSES =
            List.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS);
    private static final String AUTO_ESCALATION_REASON =
            "Automatic escalation: SLA resolution deadline breached";

    private final TicketRepository ticketRepository;
    private final AuditLogService auditLogService;

    @Scheduled(fixedRateString = "${app.sla.scheduler-rate-ms:60000}")
    @Transactional
    public int escalateBreachedTickets() {
        LocalDateTime now = LocalDateTime.now();
        List<Ticket> breached = ticketRepository.findBreachedTicketsForAutoEscalation(MONITORED_STATUSES, now);

        for (Ticket ticket : breached) {
            ticket.setIsEscalated(Boolean.TRUE);
            ticket.setEscalatedAt(now);
            ticket.setEscalationReason(AUTO_ESCALATION_REASON);
            ticketRepository.save(ticket);

            auditLogService.record(
                    ticket,
                    null,
                    "SYSTEM_AUTO_ESCALATION",
                    "NOT_ESCALATED",
                    AUTO_ESCALATION_REASON
            );
            log.warn("Auto-escalated ticket {} (SLA due at {})", ticket.getTicketCode(), ticket.getSlaDueAt());
        }

        return breached.size();
    }
}
