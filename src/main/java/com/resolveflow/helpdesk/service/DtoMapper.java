package com.resolveflow.helpdesk.service;

import com.resolveflow.helpdesk.dto.CategoryDto;
import com.resolveflow.helpdesk.dto.SlaPolicyDto;
import com.resolveflow.helpdesk.dto.TicketAuditLogDto;
import com.resolveflow.helpdesk.dto.TicketCommentDto;
import com.resolveflow.helpdesk.dto.TicketResponse;
import com.resolveflow.helpdesk.dto.UserSummaryDto;
import com.resolveflow.helpdesk.entity.Category;
import com.resolveflow.helpdesk.entity.SlaPolicy;
import com.resolveflow.helpdesk.entity.Ticket;
import com.resolveflow.helpdesk.entity.TicketAuditLog;
import com.resolveflow.helpdesk.entity.TicketComment;
import com.resolveflow.helpdesk.entity.User;
import org.springframework.stereotype.Component;

@Component
public class DtoMapper {

    public UserSummaryDto toUserSummary(User user) {
        return new UserSummaryDto(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getDepartment(),
                user.getActive(),
                user.getCreatedAt()
        );
    }

    public CategoryDto toCategoryDto(Category category) {
        return new CategoryDto(category.getId(), category.getName());
    }

    public SlaPolicyDto toSlaPolicyDto(SlaPolicy policy) {
        return new SlaPolicyDto(
                policy.getId(),
                policy.getPriority(),
                policy.getResponseTimeMinutes(),
                policy.getResolutionTimeMinutes()
        );
    }

    public TicketResponse toTicketResponse(Ticket ticket) {
        User assignee = ticket.getAssignee();
        return new TicketResponse(
                ticket.getId(),
                ticket.getTicketCode(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getPriority(),
                ticket.getStatus(),
                ticket.getCategory().getId(),
                ticket.getCategory().getName(),
                ticket.getRequester().getId(),
                ticket.getRequester().getFullName(),
                ticket.getRequester().getEmail(),
                ticket.getRequester().getDepartment(),
                assignee != null ? assignee.getId() : null,
                assignee != null ? assignee.getFullName() : null,
                assignee != null ? assignee.getEmail() : null,
                ticket.getSlaDueAt(),
                ticket.getPausedAt(),
                ticket.getTotalPausedMinutes(),
                ticket.getIsEscalated(),
                ticket.getEscalationReason(),
                ticket.getEscalatedAt(),
                ticket.getCreatedAt(),
                ticket.getResolvedAt()
        );
    }

    public TicketCommentDto toCommentDto(TicketComment comment) {
        User author = comment.getAuthor();
        return new TicketCommentDto(
                comment.getId(),
                author.getId(),
                author.getFullName(),
                author.getRole(),
                comment.getContent(),
                comment.getIsInternalNote(),
                comment.getCreatedAt()
        );
    }

    public TicketAuditLogDto toAuditLogDto(TicketAuditLog log) {
        User actor = log.getActor();
        return new TicketAuditLogDto(
                log.getId(),
                actor != null ? actor.getId() : null,
                actor != null ? actor.getFullName() : "System SLA Scheduler",
                actor != null ? actor.getRole().name() : "SYSTEM",
                log.getActionType(),
                log.getOldValue(),
                log.getNewValue(),
                log.getCreatedAt()
        );
    }
}
