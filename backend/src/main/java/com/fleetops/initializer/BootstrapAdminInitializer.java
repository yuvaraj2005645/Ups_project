package com.fleetops.initializer;

import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.model.UserApprovalStatus;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class BootstrapAdminInitializer implements CommandLineRunner {

    private final Environment environment;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        String adminEmail = environment.getProperty("FLEETOPS_BOOTSTRAP_ADMIN_EMAIL", "").trim().toLowerCase();
        String adminPass = environment.getProperty("FLEETOPS_BOOTSTRAP_ADMIN_PASSWORD", "");
        String adminName = environment.getProperty("FLEETOPS_BOOTSTRAP_ADMIN_NAME", "FleetOps Administrator").trim();

        if (!adminEmail.isEmpty() && !adminPass.isBlank()) {
            if (adminPass.length() < 8) {
                log.warn("Skipping initial administrator bootstrap: FLEETOPS_BOOTSTRAP_ADMIN_PASSWORD must be at least 8 characters.");
            } else if (userRepository.findByEmailIgnoreCase(adminEmail).isEmpty()) {
                Role bootstrapRole = userRepository.findByRole(Role.SUPER_ADMIN).isEmpty()
                        ? Role.SUPER_ADMIN
                        : Role.ADMIN;
                userRepository.save(User.builder()
                        .id("USR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                        .name(adminName.isEmpty() ? "FleetOps Administrator" : adminName)
                        .email(adminEmail)
                        .password(passwordEncoder.encode(adminPass))
                        .role(bootstrapRole)
                        .approvalStatus(UserApprovalStatus.APPROVED)
                        .active(true)
                        .tokenVersion(0L)
                        .createdAt(LocalDateTime.now())
                        .updatedAt(LocalDateTime.now())
                        .build());
                log.info("Initialized environment-configured administrator account ({}): {}", bootstrapRole, adminEmail);
            }
        } else {
            log.debug("Initial administrator bootstrap skipped (FLEETOPS_BOOTSTRAP_ADMIN_EMAIL / PASSWORD not set).");
        }
    }
}
