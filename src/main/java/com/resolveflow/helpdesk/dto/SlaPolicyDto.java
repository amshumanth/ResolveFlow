package com.resolveflow.helpdesk.dto;

import com.resolveflow.helpdesk.entity.Priority;

public record SlaPolicyDto(
        Long id,
        Priority priority,
        Integer responseTimeMinutes,
        Integer resolutionTimeMinutes
) {}
