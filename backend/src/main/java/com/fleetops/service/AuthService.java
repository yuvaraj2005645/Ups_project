package com.fleetops.service;

import com.fleetops.dto.LoginRequest;
import com.fleetops.dto.LoginResponse;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.User;
import com.fleetops.repository.InMemoryDataStore;
import com.fleetops.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final InMemoryDataStore dataStore;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UserService userService;

    public LoginResponse login(LoginRequest request) {
        String identifier = request.getEmail().trim();
        User user = dataStore.findUserByEmail(identifier)
                .or(() -> dataStore.findAllUsers().stream()
                        .filter(candidate -> candidate.getId().equalsIgnoreCase(identifier))
                        .findFirst())
                .orElseThrow(() -> new BusinessRuleException("Invalid email or password"));

        if (!user.isActive()) {
            throw new BusinessRuleException("Account is disabled. Please contact administrator.");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessRuleException("Invalid email or password");
        }

        user.setLastLogin(LocalDateTime.now());
        dataStore.saveUser(user);

        String token = jwtUtil.generateToken(user);
        return LoginResponse.builder()
                .token(token)
                .user(userService.toDTO(user))
                .build();
    }

    public UserDTO getCurrentUser(String email) {
        User user = dataStore.findUserByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
        return userService.toDTO(user);
    }
}
