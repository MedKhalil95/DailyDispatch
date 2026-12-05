package com.dailydispatch.dispatch.auth;

import java.io.Serializable;

/**
 * The signed-in user (Spring Security principal). Plain getters on purpose:
 * The JSP pages read {@code ${user.displayName}} through {@code getDisplayName()}.
 * Serializable because Spring Session (JDBC) stores the security context.
 */
public final class AppUser implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final String MANAGER = "manager";
    public static final String EMPLOYEE = "employee";
    public static final String DELEGATION = "delegation";

    private final String username;
    private final String role;
    private final String displayName;

    public AppUser(String username, String role, String displayName) {
        this.username = username;
        this.role = role;
        this.displayName = displayName == null || displayName.isBlank() ? username : displayName;
    }

    public String getUsername() { return username; }
    public String getRole() { return role; }
    public String getDisplayName() { return displayName; }

    public boolean isManager() { return MANAGER.equals(role); }
    public boolean isEmployee() { return EMPLOYEE.equals(role); }
    public boolean isDelegation() { return DELEGATION.equals(role); }

    @Override
    public String toString() {
        return "AppUser[" + username + "/" + role + "]";
    }
}
