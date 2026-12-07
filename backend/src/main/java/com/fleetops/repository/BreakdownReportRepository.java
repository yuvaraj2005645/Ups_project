package com.fleetops.repository;

import com.fleetops.model.BreakdownReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BreakdownReportRepository extends JpaRepository<BreakdownReport, String> {
    List<BreakdownReport> findByDriverIdOrderByReportedAtDesc(String driverId);
    List<BreakdownReport> findAllByOrderByReportedAtDesc();
}
