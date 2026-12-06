package com.fleetops.repository;

import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.model.UserApprovalStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findByResetPasswordToken(String resetPasswordToken);
    List<User> findByRole(Role role);
    List<User> findByRoleIn(Collection<Role> roles);
    long countByRoleAndActiveTrue(Role role);
    List<User> findByApprovalStatusOrderByCreatedAtDesc(UserApprovalStatus approvalStatus);
}
