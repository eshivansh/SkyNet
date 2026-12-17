package com.skynet.security;

import com.skynet.enums.Permission;
import com.skynet.enums.Role;
import com.skynet.exception.AccessDeniedException;

/**
 * Who is using the app right now: the role chosen on the start screen, plus the passenger ID
 * in passenger mode. Every action checks its permission here before it runs.
 */
public class Session {
    private final Role role;
    private final String passengerId;   // null for the booking counter and the admin

    public Session(Role role, String passengerId) {
        this.role = role;
        this.passengerId = passengerId;
    }

    /** True if the role has this permission. Used to decide, e.g., whether to ask for a passenger ID. */
    public boolean can(Permission permission) {
        return role.has(permission);
    }

    /** Stops the action with an error if the role lacks this permission. */
    public void require(Permission permission) {
        if (!can(permission)) {
            throw new AccessDeniedException(role.getLabel() + " is not allowed to do this.");
        }
    }

    public Role getRole() {
        return role;
    }

    /** The passenger this session acts for (only in passenger mode). */
    public String getPassengerId() {
        if (passengerId == null) {
            throw new AccessDeniedException("Only the passenger has their own tickets and wallet.");
        }
        return passengerId;
    }
}
