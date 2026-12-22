package com.resolveflow.helpdesk.controller;

import com.resolveflow.helpdesk.dto.CategoryDto;
import com.resolveflow.helpdesk.dto.SlaPolicyDto;
import com.resolveflow.helpdesk.dto.UpdateSlaPolicyRequest;
import com.resolveflow.helpdesk.entity.Priority;
import com.resolveflow.helpdesk.service.SlaPolicyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PolicyAndCategoryController {

    private final SlaPolicyService slaPolicyService;

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryDto>> getCategories() {
        return ResponseEntity.ok(slaPolicyService.getAllCategories());
    }

    @GetMapping("/sla-policies")
    public ResponseEntity<List<SlaPolicyDto>> getSlaPolicies() {
        return ResponseEntity.ok(slaPolicyService.getAllPolicies());
    }

    @PutMapping("/sla-policies/{priority}")
    @PreAuthorize("hasRole('LEAD')")
    public ResponseEntity<SlaPolicyDto> updateSlaPolicy(
            @PathVariable Priority priority,
            @Valid @RequestBody UpdateSlaPolicyRequest request
    ) {
        return ResponseEntity.ok(slaPolicyService.updatePolicy(priority, request));
    }
}
