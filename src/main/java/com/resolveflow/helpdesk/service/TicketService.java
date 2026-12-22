package com.resolveflow.helpdesk.service;

import com.resolveflow.helpdesk.dto.AgentWorkloadDto;
import com.resolveflow.helpdesk.dto.AssignTicketRequest;
import com.resolveflow.helpdesk.dto.CreateCommentRequest;
import com.resolveflow.helpdesk.dto.CreateTicketRequest;
import com.resolveflow.helpdesk.dto.DashboardSummaryResponse;
import com.resolveflow.helpdesk.dto.EscalateTicketRequest;
import com.resolveflow.helpdesk.dto.TicketAuditLogDto;
import com.resolveflow.helpdesk.dto.TicketCommentDto;
import com.resolveflow.helpdesk.dto.TicketDetailResponse;
import com.resolveflow.helpdesk.dto.TicketResponse;
import com.resolveflow.helpdesk.dto.UpdateStatusRequest;
import com.resolveflow.helpdesk.dto.UserSummaryDto;
import com.resolveflow.helpdesk.entity.Category;
import com.resolveflow.helpdesk.entity.Priority;
import com.resolveflow.helpdesk.entity.Role;
import com.resolveflow.helpdesk.entity.SlaPolicy;
import com.resolveflow.helpdesk.entity.Ticket;
import com.resolveflow.helpdesk.entity.TicketComment;
import com.resolveflow.helpdesk.entity.TicketStatus;
import com.resolveflow.helpdesk.entity.User;
import com.resolveflow.helpdesk.exception.BadRequestException;
import com.resolveflow.helpdesk.exception.ForbiddenOperationException;
import com.resolveflow.helpdesk.exception.InvalidStateTransitionException;
import com.resolveflow.helpdesk.exception.ResourceNotFoundException;
import com.resolveflow.helpdesk.repository.CategoryRepository;
import com.resolveflow.helpdesk.repository.SlaPolicyRepository;
import com.resolveflow.helpdesk.repository.TicketAuditLogRepository;
import com.resolveflow.helpdesk.repository.TicketCommentRepository;
import com.resolveflow.helpdesk.repository.TicketRepository;
import com.resolveflow.helpdesk.repository.UserRepository;
import com.resolveflow.helpdesk.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TicketService {

    public static final Set<TicketStatus> ACTIVE_WORKLOAD_STATUSES =
            EnumSet.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS, TicketStatus.PENDING_USER);

    private final TicketRepository ticketRepository;
    private final TicketCommentRepository commentRepository;
    private final TicketAuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final SlaPolicyRepository slaPolicyRepository;
    private final AuditLogService auditLogService;
    private final DtoMapper dtoMapper;

    /**
     * Creates a new ticket for an EMPLOYEE, auto-assigns the least-busy active AGENT
     * (tie-breaking by lowest user ID), calculates slaDueAt from the configured SLA policy,
     * and records immutable audit entries.
     */
    @Transactional
    public TicketResponse createTicket(CreateTicketRequest request, UserPrincipal principal) {
        User requester = findUserById(principal.getId());
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + request.categoryId()));
        SlaPolicy policy = slaPolicyRepository.findByPriority(request.priority())
                .orElseThrow(() -> new ResourceNotFoundException("SLA policy missing for priority: " + request.priority()));

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime slaDueAt = now.plusMinutes(policy.getResolutionTimeMinutes());
        User assignee = findLeastBusyActiveAgent();

        // Save with a temporary unique code (<= 32 chars), flush to obtain the auto-generated ID,
        // then assign deterministic human-readable ticket code (e.g. INC-1006).
        String tempCode = "TMP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Ticket ticket = Ticket.builder()
                .ticketCode(tempCode)
                .title(request.title().trim())
                .description(request.description().trim())
                .priority(request.priority())
                .status(TicketStatus.OPEN)
                .category(category)
                .requester(requester)
                .assignee(assignee)
                .slaDueAt(slaDueAt)
                .totalPausedMinutes(0L)
                .isEscalated(Boolean.FALSE)
                .createdAt(now)
                .build();

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        saved.setTicketCode("INC-" + (1000L + saved.getId()));
        saved = ticketRepository.save(saved);

        auditLogService.record(
                saved,
                requester,
                "TICKET_CREATED",
                null,
                saved.getTicketCode() + " [" + saved.getPriority().name() + "]"
        );

        if (assignee != null) {
            auditLogService.record(
                    saved,
                    null,
                    "AUTO_ASSIGNED",
                    "UNASSIGNED",
                    assignee.getFullName()
            );
        }

        return dtoMapper.toTicketResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> getTicketsForUser(
            UserPrincipal principal,
            TicketStatus status,
            Priority priority,
            Boolean escalated
    ) {
        List<Ticket> tickets = switch (principal.getRole()) {
            case EMPLOYEE -> ticketRepository.findFilteredByRequester(principal.getId(), status, priority, escalated);
            case AGENT -> ticketRepository.findFilteredByAssignee(principal.getId(), status, priority, escalated);
            case LEAD -> ticketRepository.findFilteredAll(status, priority, escalated);
        };
        return tickets.stream().map(dtoMapper::toTicketResponse).toList();
    }

    @Transactional(readOnly = true)
    public TicketDetailResponse getTicketDetail(Long ticketId, UserPrincipal principal) {
        Ticket ticket = findTicketWithAssociations(ticketId);
        verifyReadAccess(ticket, principal);

        SlaPolicy policy = slaPolicyRepository.findByPriority(ticket.getPriority()).orElse(null);
        Integer responseSla = policy != null ? policy.getResponseTimeMinutes() : null;
        Integer resolutionSla = policy != null ? policy.getResolutionTimeMinutes() : null;

        boolean hideInternalNotes = principal.getRole() == Role.EMPLOYEE;
        List<TicketCommentDto> comments = commentRepository.findByTicketIdWithAuthor(ticketId)
                .stream()
                .filter(c -> !hideInternalNotes || !Boolean.TRUE.equals(c.getIsInternalNote()))
                .map(dtoMapper::toCommentDto)
                .toList();

        List<TicketAuditLogDto> auditLogs = auditLogRepository.findByTicketIdWithActor(ticketId)
                .stream()
                .map(dtoMapper::toAuditLogDto)
                .toList();

        return new TicketDetailResponse(
                dtoMapper.toTicketResponse(ticket),
                responseSla,
                resolutionSla,
                comments,
                auditLogs
        );
    }

    /**
     * Transitions ticket status according to the strict state machine, applying SLA
     * pause/resume timestamp math and recording audit history.
     */
    @Transactional
    public TicketResponse updateTicketStatus(Long ticketId, UpdateStatusRequest request, UserPrincipal principal) {
        Ticket ticket = findTicketWithAssociations(ticketId);
        User actor = findUserById(principal.getId());
        TicketStatus oldStatus = ticket.getStatus();
        TicketStatus targetStatus = request.status();

        verifyStatusUpdatePermission(ticket, principal, oldStatus, targetStatus);

        if (oldStatus == targetStatus) {
            throw new InvalidStateTransitionException("Ticket is already in status " + targetStatus);
        }
        if (!oldStatus.canTransitionTo(targetStatus)) {
            throw new InvalidStateTransitionException(
                    "Invalid status transition from " + oldStatus + " to " + targetStatus
            );
        }

        LocalDateTime now = LocalDateTime.now();

        if (oldStatus == TicketStatus.PENDING_USER && targetStatus == TicketStatus.IN_PROGRESS) {
            applySlaResumeIfPending(ticket, actor, now);
        } else {
            ticket.setStatus(targetStatus);
            if (targetStatus == TicketStatus.PENDING_USER) {
                ticket.setPausedAt(now);
                auditLogService.record(
                        ticket,
                        actor,
                        "SLA_PAUSED",
                        "ACTIVE",
                        "Paused awaiting requester details"
                );
            } else if (targetStatus == TicketStatus.RESOLVED) {
                ticket.setResolvedAt(now);
            } else if (oldStatus == TicketStatus.RESOLVED && targetStatus == TicketStatus.IN_PROGRESS) {
                ticket.setResolvedAt(null);
            }

            auditLogService.record(
                    ticket,
                    actor,
                    "STATUS_CHANGED",
                    oldStatus.name(),
                    targetStatus.name()
            );
        }

        if (request.note() != null && !request.note().isBlank()) {
            TicketComment noteComment = TicketComment.builder()
                    .ticket(ticket)
                    .author(actor)
                    .content(request.note().trim())
                    .isInternalNote(Boolean.FALSE)
                    .createdAt(now)
                    .build();
            commentRepository.save(noteComment);
        }

        Ticket saved = ticketRepository.save(ticket);
        return dtoMapper.toTicketResponse(saved);
    }

    @Transactional
    public TicketResponse assignTicket(Long ticketId, AssignTicketRequest request, UserPrincipal principal) {
        Ticket ticket = findTicketWithAssociations(ticketId);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new BadRequestException("Cannot reassign a CLOSED ticket");
        }

        User actor = findUserById(principal.getId());
        User newAssignee = findUserById(request.assigneeId());

        if (newAssignee.getRole() != Role.AGENT || !Boolean.TRUE.equals(newAssignee.getActive())) {
            throw new BadRequestException("Target assignee must be an active support AGENT");
        }

        String oldAssigneeName = ticket.getAssignee() != null ? ticket.getAssignee().getFullName() : "UNASSIGNED";
        if (ticket.getAssignee() != null && ticket.getAssignee().getId().equals(newAssignee.getId())) {
            throw new BadRequestException("Ticket is already assigned to " + newAssignee.getFullName());
        }

        ticket.setAssignee(newAssignee);
        Ticket saved = ticketRepository.save(ticket);

        auditLogService.record(
                saved,
                actor,
                "REASSIGNED",
                oldAssigneeName,
                newAssignee.getFullName()
        );

        return dtoMapper.toTicketResponse(saved);
    }

    @Transactional
    public TicketResponse escalateTicket(Long ticketId, EscalateTicketRequest request, UserPrincipal principal) {
        Ticket ticket = findTicketWithAssociations(ticketId);
        if (ticket.getAssignee() == null || !ticket.getAssignee().getId().equals(principal.getId())) {
            throw new ForbiddenOperationException("Only the assigned agent can manually escalate this ticket");
        }
        if (ticket.getStatus() == TicketStatus.RESOLVED || ticket.getStatus() == TicketStatus.CLOSED) {
            throw new BadRequestException("Cannot escalate a ticket that is already " + ticket.getStatus());
        }
        if (Boolean.TRUE.equals(ticket.getIsEscalated())) {
            throw new BadRequestException("Ticket is already escalated");
        }

        User actor = findUserById(principal.getId());
        LocalDateTime now = LocalDateTime.now();
        String reason = request.reason().trim();

        ticket.setIsEscalated(Boolean.TRUE);
        ticket.setEscalationReason(reason);
        ticket.setEscalatedAt(now);
        Ticket saved = ticketRepository.save(ticket);

        auditLogService.record(
                saved,
                actor,
                "MANUAL_ESCALATION",
                "NOT_ESCALATED",
                reason
        );

        return dtoMapper.toTicketResponse(saved);
    }

    /**
     * Adds a public comment or internal staff note. When an EMPLOYEE replies on a
     * PENDING_USER ticket, automatically resumes the SLA clock and transitions back to IN_PROGRESS.
     */
    @Transactional
    public TicketCommentDto addComment(Long ticketId, CreateCommentRequest request, UserPrincipal principal) {
        Ticket ticket = findTicketWithAssociations(ticketId);
        verifyReadAccess(ticket, principal);

        boolean internalNote = Boolean.TRUE.equals(request.isInternalNote());
        if (principal.getRole() == Role.EMPLOYEE && internalNote) {
            throw new ForbiddenOperationException("Employees are not permitted to post internal staff notes");
        }

        User author = findUserById(principal.getId());
        LocalDateTime now = LocalDateTime.now();

        TicketComment comment = TicketComment.builder()
                .ticket(ticket)
                .author(author)
                .content(request.content().trim())
                .isInternalNote(internalNote)
                .createdAt(now)
                .build();
        TicketComment savedComment = commentRepository.save(comment);

        if (principal.getRole() == Role.EMPLOYEE && ticket.getStatus() == TicketStatus.PENDING_USER) {
            applySlaResumeIfPending(ticket, author, now);
            ticketRepository.save(ticket);
        }

        return dtoMapper.toCommentDto(savedComment);
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getDashboardSummary(UserPrincipal principal) {
        List<Ticket> scopedTickets = principal.getRole() == Role.LEAD
                ? ticketRepository.findAll()
                : ticketRepository.findAllByAssigneeId(principal.getId());

        long openCount = scopedTickets.stream().filter(t -> t.getStatus() == TicketStatus.OPEN).count();
        long inProgressCount = scopedTickets.stream().filter(t -> t.getStatus() == TicketStatus.IN_PROGRESS).count();
        long pausedCount = scopedTickets.stream().filter(t -> t.getStatus() == TicketStatus.PENDING_USER).count();
        long escalatedCount = scopedTickets.stream()
                .filter(t -> Boolean.TRUE.equals(t.getIsEscalated())
                        && t.getStatus() != TicketStatus.RESOLVED
                        && t.getStatus() != TicketStatus.CLOSED)
                .count();
        long resolvedCount = scopedTickets.stream().filter(t -> t.getStatus() == TicketStatus.RESOLVED).count();
        long closedCount = scopedTickets.stream().filter(t -> t.getStatus() == TicketStatus.CLOSED).count();

        List<User> activeAgents = userRepository.findByRoleAndActiveTrueOrderByIdAsc(Role.AGENT);
        List<Ticket> allTickets = principal.getRole() == Role.LEAD ? scopedTickets : ticketRepository.findAll();

        List<AgentWorkloadDto> workloads = activeAgents.stream()
                .map(agent -> {
                    List<Ticket> assigned = allTickets.stream()
                            .filter(t -> t.getAssignee() != null && t.getAssignee().getId().equals(agent.getId()))
                            .toList();
                    long aOpen = assigned.stream().filter(t -> t.getStatus() == TicketStatus.OPEN).count();
                    long aInProgress = assigned.stream().filter(t -> t.getStatus() == TicketStatus.IN_PROGRESS).count();
                    long aPaused = assigned.stream().filter(t -> t.getStatus() == TicketStatus.PENDING_USER).count();
                    long aEscalated = assigned.stream()
                            .filter(t -> Boolean.TRUE.equals(t.getIsEscalated())
                                    && t.getStatus() != TicketStatus.RESOLVED
                                    && t.getStatus() != TicketStatus.CLOSED)
                            .count();
                    return new AgentWorkloadDto(
                            agent.getId(),
                            agent.getFullName(),
                            agent.getEmail(),
                            agent.getDepartment(),
                            aOpen,
                            aInProgress,
                            aPaused,
                            aOpen + aInProgress + aPaused,
                            aEscalated
                    );
                })
                .toList();

        return new DashboardSummaryResponse(
                openCount,
                inProgressCount,
                pausedCount,
                escalatedCount,
                resolvedCount,
                closedCount,
                scopedTickets.size(),
                workloads
        );
    }

    @Transactional(readOnly = true)
    public List<UserSummaryDto> getActiveAgents() {
        return userRepository.findByRoleAndActiveTrueOrderByIdAsc(Role.AGENT)
                .stream()
                .map(dtoMapper::toUserSummary)
                .toList();
    }

    /**
     * Least-busy active agent auto-assignment: counts tickets in OPEN, IN_PROGRESS, PENDING_USER
     * and breaks ties by lowest user ID. Returns null if no active agents exist.
     */
    private User findLeastBusyActiveAgent() {
        List<User> activeAgents = userRepository.findByRoleAndActiveTrueOrderByIdAsc(Role.AGENT);
        if (activeAgents.isEmpty()) {
            return null;
        }

        Map<Long, Long> activeCountsByAgent = new HashMap<>();
        for (Object[] row : ticketRepository.countActiveTicketsGroupedByAssignee(ACTIVE_WORKLOAD_STATUSES)) {
            Long agentId = (Long) row[0];
            Long count = (Long) row[1];
            activeCountsByAgent.put(agentId, count);
        }

        return activeAgents.stream()
                .min(Comparator
                        .comparingLong((User agent) -> activeCountsByAgent.getOrDefault(agent.getId(), 0L))
                        .thenComparingLong(User::getId))
                .orElse(null);
    }

    /**
     * Resumes the SLA clock from PENDING_USER -> IN_PROGRESS:
     * adds paused minutes to totalPausedMinutes, shifts slaDueAt forward by the exact
     * paused Duration, clears pausedAt, and records audit entries.
     */
    private void applySlaResumeIfPending(Ticket ticket, User actor, LocalDateTime now) {
        Duration pausedDuration = ticket.getPausedAt() != null
                ? Duration.between(ticket.getPausedAt(), now)
                : Duration.ZERO;
        if (pausedDuration.isNegative()) {
            pausedDuration = Duration.ZERO;
        }

        long pausedMinutes = pausedDuration.toMinutes();
        ticket.setTotalPausedMinutes(ticket.getTotalPausedMinutes() + pausedMinutes);
        ticket.setSlaDueAt(ticket.getSlaDueAt().plus(pausedDuration));
        ticket.setPausedAt(null);
        ticket.setStatus(TicketStatus.IN_PROGRESS);

        auditLogService.record(
                ticket,
                actor,
                "STATUS_CHANGED",
                TicketStatus.PENDING_USER.name(),
                TicketStatus.IN_PROGRESS.name()
        );
        auditLogService.record(
                ticket,
                actor,
                "SLA_RESUMED",
                "PAUSED",
                "Resumed +" + pausedMinutes + "m (SLA due shifted to " + ticket.getSlaDueAt() + ")"
        );
    }

    private void verifyReadAccess(Ticket ticket, UserPrincipal principal) {
        switch (principal.getRole()) {
            case EMPLOYEE -> {
                if (!ticket.getRequester().getId().equals(principal.getId())) {
                    throw new ForbiddenOperationException("Employees can only view their own tickets");
                }
            }
            case AGENT -> {
                if (ticket.getAssignee() == null || !ticket.getAssignee().getId().equals(principal.getId())) {
                    throw new ForbiddenOperationException("Agents can only view tickets assigned to them");
                }
            }
            case LEAD -> {
                // Team Leads have organization-wide visibility.
            }
        }
    }

    private void verifyStatusUpdatePermission(
            Ticket ticket,
            UserPrincipal principal,
            TicketStatus oldStatus,
            TicketStatus targetStatus
    ) {
        switch (principal.getRole()) {
            case EMPLOYEE -> {
                if (!ticket.getRequester().getId().equals(principal.getId())) {
                    throw new ForbiddenOperationException("You can only update your own tickets");
                }
                boolean allowedEmployeeResolutionAction = oldStatus == TicketStatus.RESOLVED
                        && (targetStatus == TicketStatus.CLOSED || targetStatus == TicketStatus.IN_PROGRESS);
                if (!allowedEmployeeResolutionAction) {
                    throw new ForbiddenOperationException(
                            "Employees can only close or reopen a RESOLVED ticket"
                    );
                }
            }
            case AGENT -> {
                if (ticket.getAssignee() == null || !ticket.getAssignee().getId().equals(principal.getId())) {
                    throw new ForbiddenOperationException("Agents can only update tickets assigned to them");
                }
            }
            case LEAD -> {
                // Leads may update any ticket within the state machine.
            }
        }
    }

    private Ticket findTicketWithAssociations(Long ticketId) {
        return ticketRepository.findByIdWithAssociations(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id: " + ticketId));
    }

    private User findUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
    }
}
