package com.resolveflow.helpdesk.dto;

import com.resolveflow.helpdesk.entity.Role;

import java.time.LocalDateTime;

public record TicketCommentDto(
        Long id,
        Long authorId,
        String authorName,
        Role authorRole,
        String content,
        Boolean isInternalNote,
        LocalDateTime createdAt
) {}
