package com.fleetops.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

@Getter
public class FleetOpsUserDetails extends User {

    private final String userId;
    private final long tokenVersion;

    public FleetOpsUserDetails(
            String userId,
            String username,
            String password,
            boolean enabled,
            long tokenVersion,
            Collection<? extends GrantedAuthority> authorities
    ) {
        super(username, password, enabled, true, true, true, authorities);
        this.userId = userId;
        this.tokenVersion = tokenVersion;
    }
}
