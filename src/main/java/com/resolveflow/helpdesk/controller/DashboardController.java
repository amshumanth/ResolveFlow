package com.resolveflow.helpdesk.controller;

import com.resolveflow.helpdesk.dto.CreateUserRequest;
import com.resolveflow.helpdesk.dto.DashboardSummaryResponse;
import com.resolveflow.helpdesk.dto.UserSummaryDto;
import com.resolveflow.helpdesk.security.UserPrincipal;
import com.resolveflow.helpdesk.service.AuthService;
import com.resolveflow.helpdesk.service.TicketService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DashboardController {

    private final TicketService ticketService;
    private final AuthService authService;

    @GetMapping("/dashboard/summary")
    @PreAuthorize("hasAnyRole('AGENT', 'LEAD')")
    public ResponseEntity<DashboardSummaryResponse> getDashboardSummary(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ticketService.getDashboardSummary(principal));
    }

    @GetMapping("/users/agents")
    @PreAuthorize("hasAnyRole('AGENT', 'LEAD')")
    public ResponseEntity<List<UserSummaryDto>> getActiveAgents() {
        return ResponseEntity.ok(ticketService.getActiveAgents());
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('LEAD')")
    public ResponseEntity<List<UserSummaryDto>> getAllUsers() {
        return ResponseEntity.ok(authService.getAllUsers());
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('LEAD')")
    public ResponseEntity<UserSummaryDto> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.createUserByLead(request));
    }

    @PatchMapping("/users/{id}/active")
    @PreAuthorize("hasRole('LEAD')")
    public ResponseEntity<UserSummaryDto> toggleUserActive(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(authService.toggleUserActive(id, principal));
    }
}
