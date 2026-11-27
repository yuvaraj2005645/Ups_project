package com.fleetops.repository;
import com.fleetops.model.Driver;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface DriverRepository extends JpaRepository<Driver, String> {
    Optional<Driver> findByUserId(String userId);
    Optional<Driver> findByEmailIgnoreCase(String email);
}
