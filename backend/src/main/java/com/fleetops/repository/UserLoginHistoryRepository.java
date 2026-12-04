package com.fleetops.repository;

import com.fleetops.model.UserLoginHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserLoginHistoryRepository extends JpaRepository<UserLoginHistory, String> {
    List<UserLoginHistory> findTop25ByUserIdOrderByLoginAtDesc(String userId);
}
