package com.resolveflow.helpdesk.dto;

public record AuthResponse(
        String token,
        UserSummaryDto user
) {}
