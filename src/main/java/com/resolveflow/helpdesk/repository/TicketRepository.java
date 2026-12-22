package com.resolveflow.helpdesk.repository;

import com.resolveflow.helpdesk.entity.Priority;
import com.resolveflow.helpdesk.entity.Ticket;
import com.resolveflow.helpdesk.entity.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    @Query("""
            SELECT t FROM Ticket t
            JOIN FETCH t.category
            JOIN FETCH t.requester
            LEFT JOIN FETCH t.assignee
            WHERE t.id = :id
            """)
    Optional<Ticket> findByIdWithAssociations(@Param("id") Long id);

    @Query("""
            SELECT t FROM Ticket t
            JOIN FETCH t.category
            JOIN FETCH t.requester
            LEFT JOIN FETCH t.assignee
            WHERE t.requester.id = :requesterId
              AND (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:escalated IS NULL OR t.isEscalated = :escalated)
            ORDER BY t.createdAt DESC
            """)
    List<Ticket> findFilteredByRequester(
            @Param("requesterId") Long requesterId,
            @Param("status") TicketStatus status,
            @Param("priority") Priority priority,
            @Param("escalated") Boolean escalated
    );

    @Query("""
            SELECT t FROM Ticket t
            JOIN FETCH t.category
            JOIN FETCH t.requester
            LEFT JOIN FETCH t.assignee
            WHERE t.assignee.id = :assigneeId
              AND (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:escalated IS NULL OR t.isEscalated = :escalated)
            ORDER BY t.isEscalated DESC, t.slaDueAt ASC
            """)
    List<Ticket> findFilteredByAssignee(
            @Param("assigneeId") Long assigneeId,
            @Param("status") TicketStatus status,
            @Param("priority") Priority priority,
            @Param("escalated") Boolean escalated
    );

    @Query("""
            SELECT t FROM Ticket t
            JOIN FETCH t.category
            JOIN FETCH t.requester
            LEFT JOIN FETCH t.assignee
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:escalated IS NULL OR t.isEscalated = :escalated)
            ORDER BY t.isEscalated DESC, t.slaDueAt ASC
            """)
    List<Ticket> findFilteredAll(
            @Param("status") TicketStatus status,
            @Param("priority") Priority priority,
            @Param("escalated") Boolean escalated
    );

    @Query("""
            SELECT t.assignee.id, COUNT(t.id)
            FROM Ticket t
            WHERE t.assignee IS NOT NULL
              AND t.status IN :activeStatuses
            GROUP BY t.assignee.id
            """)
    List<Object[]> countActiveTicketsGroupedByAssignee(@Param("activeStatuses") Collection<TicketStatus> activeStatuses);

    @Query("""
            SELECT t FROM Ticket t
            WHERE t.status IN :monitorStatuses
              AND t.isEscalated = false
              AND t.slaDueAt < :now
            """)
    List<Ticket> findBreachedTicketsForAutoEscalation(
            @Param("monitorStatuses") Collection<TicketStatus> monitorStatuses,
            @Param("now") LocalDateTime now
    );

    List<Ticket> findAllByAssigneeId(Long assigneeId);
}
