package com.resolveflow.helpdesk.dto;

import java.util.List;

public record DashboardSummaryResponse(
        long openCount,
        long inProgressCount,
        long pausedCount,
        long escalatedCount,
        long resolvedCount,
        long closedCount,
        long totalCount,
        List<AgentWorkloadDto> agentWorkloads
) {}
