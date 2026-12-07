package com.fleetops.repository;
import com.fleetops.model.Driver;
import com.fleetops.model.DriverStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DriverRepository extends JpaRepository<Driver, String> {
    Optional<Driver> findByUserId(String userId);
    Optional<Driver> findByEmailIgnoreCase(String email);
    Optional<Driver> findByLicenseNumberIgnoreCase(String licenseNumber);
    List<Driver> findByStatus(DriverStatus status);

    @Query("SELECT d.id, d.name FROM Driver d WHERE d.id IN :ids")
    List<Object[]> findIdAndNameByIdIn(@Param("ids") Collection<String> ids);
}
