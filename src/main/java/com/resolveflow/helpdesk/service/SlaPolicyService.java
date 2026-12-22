package com.resolveflow.helpdesk.service;

import com.resolveflow.helpdesk.dto.CategoryDto;
import com.resolveflow.helpdesk.dto.SlaPolicyDto;
import com.resolveflow.helpdesk.dto.UpdateSlaPolicyRequest;
import com.resolveflow.helpdesk.entity.Priority;
import com.resolveflow.helpdesk.entity.SlaPolicy;
import com.resolveflow.helpdesk.exception.BadRequestException;
import com.resolveflow.helpdesk.exception.ResourceNotFoundException;
import com.resolveflow.helpdesk.repository.CategoryRepository;
import com.resolveflow.helpdesk.repository.SlaPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SlaPolicyService {

    private final CategoryRepository categoryRepository;
    private final SlaPolicyRepository slaPolicyRepository;
    private final DtoMapper dtoMapper;

    @Transactional(readOnly = true)
    public List<CategoryDto> getAllCategories() {
        return categoryRepository.findAllByOrderByIdAsc()
                .stream()
                .map(dtoMapper::toCategoryDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SlaPolicyDto> getAllPolicies() {
        return slaPolicyRepository.findAllByOrderByIdAsc()
                .stream()
                .map(dtoMapper::toSlaPolicyDto)
                .toList();
    }

    @Transactional
    public SlaPolicyDto updatePolicy(Priority priority, UpdateSlaPolicyRequest request) {
        if (request.responseTimeMinutes() > request.resolutionTimeMinutes()) {
            throw new BadRequestException("Response SLA cannot exceed Resolution SLA duration");
        }
        SlaPolicy policy = slaPolicyRepository.findByPriority(priority)
                .orElseThrow(() -> new ResourceNotFoundException("SLA policy not found for priority: " + priority));
        policy.setResponseTimeMinutes(request.responseTimeMinutes());
        policy.setResolutionTimeMinutes(request.resolutionTimeMinutes());
        SlaPolicy saved = slaPolicyRepository.save(policy);
        return dtoMapper.toSlaPolicyDto(saved);
    }
}
