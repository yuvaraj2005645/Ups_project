package com.fleetops.security;

import com.fleetops.model.User;
import com.fleetops.model.UserApprovalStatus;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));

        List<SimpleGrantedAuthority> authorities = Collections.singletonList(
                new SimpleGrantedAuthority("ROLE_" + (user.getRole() != null ? user.getRole().name() : "DRIVER"))
        );

        boolean approved = user.getApprovalStatus() == null || user.getApprovalStatus() == UserApprovalStatus.APPROVED;
        boolean enabled = user.isActive() && approved;

        return new FleetOpsUserDetails(
                user.getId(),
                user.getEmail(),
                user.getPassword(),
                enabled,
                user.getTokenVersion(),
                authorities
        );
    }
}
