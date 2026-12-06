package com.fleetops.model;

public enum Role {
    SUPER_ADMIN,
    ADMIN,
    DISPATCHER,
    DRIVER;

    public boolean isSuperAdmin() {
        return this == SUPER_ADMIN;
    }

    public boolean isAdminLevel() {
        return this == SUPER_ADMIN || this == ADMIN;
    }
}
