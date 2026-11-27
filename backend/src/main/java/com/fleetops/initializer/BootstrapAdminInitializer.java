package com.fleetops.initializer;

import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class BootstrapAdminInitializer implements CommandLineRunner {

    private final Environment environment;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        String adminEmail = environment.getProperty("FLEETOPS_BOOTSTRAP_ADMIN_EMAIL", "admin@fleetops.com");
        String adminPass = environment.getProperty("FLEETOPS_BOOTSTRAP_ADMIN_PASSWORD", "admin@123456");
        String adminName = environment.getProperty("FLEETOPS_BOOTSTRAP_ADMIN_NAME", "FleetOps Administrator");

        // 1. Ensure Admin user exists
        if (userRepository.findByEmailIgnoreCase(adminEmail).isEmpty()) {
            userRepository.save(User.builder()
                    .id("USR-001")
                    .name(adminName)
                    .email(adminEmail.trim().toLowerCase())
                    .password(passwordEncoder.encode(adminPass))
                    .role(Role.ADMIN)
                    .active(true)
                    .createdAt(LocalDateTime.now())
                    .build());
            log.info("Initialized default administrator: {}", adminEmail);
        }

        // 2. Ensure Dispatcher user exists
        if (userRepository.findByEmailIgnoreCase("dispatcher@fleetops.com").isEmpty()) {
            userRepository.save(User.builder()
                    .id("USR-002")
                    .name("Priya Nair")
                    .email("dispatcher@fleetops.com")
                    .password(passwordEncoder.encode("Dispatch@123"))
                    .role(Role.DISPATCHER)
                    .active(true)
                    .createdAt(LocalDateTime.now())
                    .build());
            log.info("Initialized default dispatcher: dispatcher@fleetops.com");
        }

        // 3. Ensure Driver user exists
        if (userRepository.findByEmailIgnoreCase("driver@fleetops.com").isEmpty()) {
            userRepository.save(User.builder()
                    .id("USR-003")
                    .name("Ravi Kumar")
                    .email("driver@fleetops.com")
                    .password(passwordEncoder.encode("Driver@123"))
                    .role(Role.DRIVER)
                    .active(true)
                    .createdAt(LocalDateTime.now())
                    .build());
            log.info("Initialized default driver: driver@fleetops.com");
        }
    }
}
