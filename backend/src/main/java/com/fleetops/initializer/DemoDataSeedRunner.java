package com.fleetops.initializer;

import com.fleetops.service.DemoDataSeedService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Runs idempotent demonstration data seeding in development when fleetops.seed.enabled=true.
 * Disabled by default in production unless explicitly enabled via FLEETOPS_DEMO_SEED_ENABLED=true.
 */
@Slf4j
@Component
@Order(20)
@ConditionalOnProperty(name = "fleetops.seed.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoDataSeedRunner implements ApplicationRunner {

    private final DemoDataSeedService demoDataSeedService;

    @Override
    public void run(ApplicationArguments args) {
        log.info("FLEETOPS_DEMO_SEED_ENABLED=true detected; verifying demonstration operational dataset...");
        demoDataSeedService.seedDemoData();
    }
}
