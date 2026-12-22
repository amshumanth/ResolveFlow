package com.resolveflow.helpdesk.dto;

import com.resolveflow.helpdesk.entity.Role;

import java.time.LocalDateTime;

public record UserSummaryDto(
        Long id,
        String fullName,
        String email,
        Role role,
        String department,
        Boolean active,
        LocalDateTime createdAt
) {}
