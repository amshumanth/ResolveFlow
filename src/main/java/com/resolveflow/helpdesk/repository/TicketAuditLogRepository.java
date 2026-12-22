package com.resolveflow.helpdesk.repository;

import com.resolveflow.helpdesk.entity.TicketAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TicketAuditLogRepository extends JpaRepository<TicketAuditLog, Long> {

    @Query("""
            SELECT a FROM TicketAuditLog a
            LEFT JOIN FETCH a.actor
            WHERE a.ticket.id = :ticketId
            ORDER BY a.createdAt ASC, a.id ASC
            """)
    List<TicketAuditLog> findByTicketIdWithActor(@Param("ticketId") Long ticketId);
}
