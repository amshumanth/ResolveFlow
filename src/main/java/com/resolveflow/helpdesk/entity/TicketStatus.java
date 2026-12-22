package com.resolveflow.helpdesk.entity;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Ticket lifecycle statuses with an explicit transition matrix enforcing
 * strict state machine rules and SLA pause/resume semantics.
 */
public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    PENDING_USER,
    RESOLVED,
    CLOSED;

    private static final Map<TicketStatus, Set<TicketStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(TicketStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(OPEN, EnumSet.of(IN_PROGRESS, CLOSED));
        ALLOWED_TRANSITIONS.put(IN_PROGRESS, EnumSet.of(PENDING_USER, RESOLVED));
        ALLOWED_TRANSITIONS.put(PENDING_USER, EnumSet.of(IN_PROGRESS));
        ALLOWED_TRANSITIONS.put(RESOLVED, EnumSet.of(CLOSED, IN_PROGRESS));
        ALLOWED_TRANSITIONS.put(CLOSED, EnumSet.noneOf(TicketStatus.class));
    }

    public boolean canTransitionTo(TicketStatus target) {
        return target != null && ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(TicketStatus.class)).contains(target);
    }

    public Set<TicketStatus> allowedTargets() {
        return ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(TicketStatus.class));
    }
}
