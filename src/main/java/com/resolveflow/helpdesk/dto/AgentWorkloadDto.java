package com.resolveflow.helpdesk.dto;

public record AgentWorkloadDto(
        Long agentId,
        String fullName,
        String email,
        String department,
        long openCount,
        long inProgressCount,
        long pausedCount,
        long totalActiveCount,
        long escalatedCount
) {}
