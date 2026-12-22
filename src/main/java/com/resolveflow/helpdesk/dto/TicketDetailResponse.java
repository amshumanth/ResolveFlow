package com.resolveflow.helpdesk.dto;

import java.util.List;

public record TicketDetailResponse(
        TicketResponse ticket,
        Integer responseSlaMinutes,
        Integer resolutionSlaMinutes,
        List<TicketCommentDto> comments,
        List<TicketAuditLogDto> auditLogs
) {}
