package com.fleetops.service;

import com.fleetops.dto.CreateUserRequest;
import com.fleetops.dto.UpdateUserRequest;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private EmailService emailService;

    public List<UserDTO> getAll() {
        return userRepository.findAll().stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    public UserDTO getById(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        return toDTO(user);
    }

    public UserDTO create(CreateUserRequest request) {
        if (request.getPassword() == null || request.getPassword().length() < 8) {
            throw new BusinessRuleException("Password must be at least 8 characters long");
        }
        if (userRepository.findByEmailIgnoreCase(request.getEmail()).isPresent()) {
            throw new BusinessRuleException("User with email " + request.getEmail() + " already exists");
        }

        User user = User.builder()
                .id("USR-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(request.getName())
                .email(request.getEmail().toLowerCase().trim())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole() != null ? request.getRole() : Role.DRIVER)
                .phone(request.getPhone())
                .profilePicture(request.getProfilePicture())
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();

        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_CREATED", "USER", saved.getId(),
                "User account created for " + saved.getEmail() + " with role " + saved.getRole());
        UserDTO savedDto = toDTO(saved);
        if (emailService != null) {
            RegistrationEmailHelper.dispatchAfterCommit(savedDto, emailService::sendWelcomeEmailAsync);
        }
        return savedDto;
    }

    public UserDTO update(String id, UpdateUserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));

        if (request.getName() != null) user.setName(request.getName());
        if (request.getPhone() != null) user.setPhone(request.getPhone());
        if (request.getProfilePicture() != null) user.setProfilePicture(request.getProfilePicture());
        if (request.getActive() != null) user.setActive(request.getActive());

        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_UPDATED", "USER", id, "Profile information updated for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO updateRole(String id, Role role) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        user.setRole(role);
        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_ROLE_UPDATED", "USER", id, "Role updated to " + role + " for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO activate(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        user.setActive(true);
        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_ACTIVATED", "USER", id, "Account activated for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO deactivate(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        user.setActive(false);
        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_DEACTIVATED", "USER", id, "Account suspended/deactivated for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO resetPassword(String id, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new BusinessRuleException("New password must be at least 8 characters long");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        user.setPassword(passwordEncoder.encode(newPassword));
        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_PASSWORD_RESET", "USER", id, "Password reset by administrator for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO toDTO(User user) {
        return UserDTO.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .phone(user.getPhone())
                .profilePicture(user.getProfilePicture())
                .active(user.isActive())
                .createdAt(user.getCreatedAt())
                .lastLogin(user.getLastLogin())
                .build();
    }
}
