package com.resolveflow.helpdesk.repository;

import com.resolveflow.helpdesk.entity.TicketComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TicketCommentRepository extends JpaRepository<TicketComment, Long> {

    @Query("""
            SELECT c FROM TicketComment c
            JOIN FETCH c.author
            WHERE c.ticket.id = :ticketId
            ORDER BY c.createdAt ASC, c.id ASC
            """)
    List<TicketComment> findByTicketIdWithAuthor(@Param("ticketId") Long ticketId);
}
