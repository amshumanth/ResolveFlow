package com.resolveflow.helpdesk.service;

import com.resolveflow.helpdesk.dto.AuthResponse;
import com.resolveflow.helpdesk.dto.CreateUserRequest;
import com.resolveflow.helpdesk.dto.LoginRequest;
import com.resolveflow.helpdesk.dto.RegisterRequest;
import com.resolveflow.helpdesk.dto.UserSummaryDto;
import com.resolveflow.helpdesk.entity.Role;
import com.resolveflow.helpdesk.entity.User;
import com.resolveflow.helpdesk.exception.BadRequestException;
import com.resolveflow.helpdesk.exception.DuplicateResourceException;
import com.resolveflow.helpdesk.exception.ResourceNotFoundException;
import com.resolveflow.helpdesk.repository.UserRepository;
import com.resolveflow.helpdesk.security.JwtService;
import com.resolveflow.helpdesk.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final DtoMapper dtoMapper;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        Role assignedRole = request.role() != null ? request.role() : Role.EMPLOYEE;
        User saved = createUserEntity(
                request.fullName(),
                request.email(),
                request.password(),
                request.department(),
                assignedRole
        );
        UserPrincipal principal = new UserPrincipal(saved);
        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, dtoMapper.toUserSummary(saved));
    }

    @Transactional
    public UserSummaryDto createUserByLead(CreateUserRequest request) {
        User saved = createUserEntity(
                request.fullName(),
                request.email(),
                request.password(),
                request.department(),
                request.role()
        );
        return dtoMapper.toUserSummary(saved);
    }

    @Transactional(readOnly = true)
    public List<UserSummaryDto> getAllUsers() {
        return userRepository.findAllByOrderByIdAsc()
                .stream()
                .map(dtoMapper::toUserSummary)
                .toList();
    }

    @Transactional
    public UserSummaryDto toggleUserActive(Long userId, UserPrincipal currentLead) {
        if (userId.equals(currentLead.getId())) {
            throw new BadRequestException("You cannot deactivate your own active Lead account");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        user.setActive(!Boolean.TRUE.equals(user.getActive()));
        return dtoMapper.toUserSummary(userRepository.save(user));
    }

    private User createUserEntity(
            String fullName,
            String email,
            String rawPassword,
            String department,
            Role role
    ) {
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("An account with email '" + normalizedEmail + "' already exists");
        }

        User user = User.builder()
                .fullName(fullName.trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(role)
                .department(department.trim())
                .active(Boolean.TRUE)
                .build();
        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().trim().toLowerCase(), request.password())
        );
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, dtoMapper.toUserSummary(user));
    }

    @Transactional(readOnly = true)
    public UserSummaryDto getCurrentUser(UserPrincipal principal) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user no longer exists"));
        return dtoMapper.toUserSummary(user);
    }
}
