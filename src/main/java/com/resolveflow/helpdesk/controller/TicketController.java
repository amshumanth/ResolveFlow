package com.resolveflow.helpdesk.controller;

import com.resolveflow.helpdesk.dto.AssignTicketRequest;
import com.resolveflow.helpdesk.dto.CreateCommentRequest;
import com.resolveflow.helpdesk.dto.CreateTicketRequest;
import com.resolveflow.helpdesk.dto.EscalateTicketRequest;
import com.resolveflow.helpdesk.dto.TicketCommentDto;
import com.resolveflow.helpdesk.dto.TicketDetailResponse;
import com.resolveflow.helpdesk.dto.TicketResponse;
import com.resolveflow.helpdesk.dto.UpdateStatusRequest;
import com.resolveflow.helpdesk.entity.Priority;
import com.resolveflow.helpdesk.entity.TicketStatus;
import com.resolveflow.helpdesk.security.UserPrincipal;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    @PostMapping
    @PreAuthorize("hasRole('EMPLOYEE')")
    public ResponseEntity<TicketResponse> createTicket(
            @Valid @RequestBody CreateTicketRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.createTicket(request, principal));
    }

    @GetMapping
    public ResponseEntity<List<TicketResponse>> getTickets(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false) Boolean escalated
    ) {
        return ResponseEntity.ok(ticketService.getTicketsForUser(principal, status, priority, escalated));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TicketDetailResponse> getTicketDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ticketService.getTicketDetail(id, principal));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<TicketResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ticketService.updateTicketStatus(id, request, principal));
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasRole('LEAD')")
    public ResponseEntity<TicketResponse> assignTicket(
            @PathVariable Long id,
            @Valid @RequestBody AssignTicketRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ticketService.assignTicket(id, request, principal));
    }

    @PostMapping("/{id}/escalate")
    @PreAuthorize("hasRole('AGENT')")
    public ResponseEntity<TicketResponse> escalateTicket(
            @PathVariable Long id,
            @Valid @RequestBody EscalateTicketRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ticketService.escalateTicket(id, request, principal));
    }

    @PostMapping("/{id}/comments")
    public ResponseEntity<TicketCommentDto> addComment(
            @PathVariable Long id,
            @Valid @RequestBody CreateCommentRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.addComment(id, request, principal));
    }
}
