package com.skynet.enums;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import static com.skynet.enums.Permission.ALL_TICKETS;
import static com.skynet.enums.Permission.GATE_OPERATIONS;
import static com.skynet.enums.Permission.OWN_ACCOUNT;
import static com.skynet.enums.Permission.OWN_TICKETS;
import static com.skynet.enums.Permission.PASSENGER_DESK;
import static com.skynet.enums.Permission.TOP_UP_ANY_WALLET;
import static com.skynet.enums.Permission.VIEW_ALL_BOOKINGS;
import static com.skynet.enums.Permission.VIEW_FLIGHTS;

/**
 * The three choices on the start screen. Each role carries a fixed set of permissions
 * (role-based access control): the menu a role sees and what it may do follow from this set.
 */
public enum Role {
    // a passenger only works with their own tickets and wallet
    PASSENGER("Passenger", EnumSet.of(VIEW_FLIGHTS, OWN_TICKETS, OWN_ACCOUNT)),
    // the airport booking counter serves any passenger, but cannot change flights or delete data
    COUNTER_STAFF("Booking counter", EnumSet.of(VIEW_FLIGHTS, ALL_TICKETS, VIEW_ALL_BOOKINGS, GATE_OPERATIONS,
            PASSENGER_DESK, TOP_UP_ANY_WALLET)),
    // the admin can do everything; OWN_TICKETS and OWN_ACCOUNT are only for a passenger acting for themselves
    ADMIN("Admin", EnumSet.complementOf(EnumSet.of(OWN_TICKETS, OWN_ACCOUNT)));

    private final String label;
    private final Set<Permission> permissions;

    Role(String label, Set<Permission> permissions) {
        this.label = label;
        // read-only, so no code can give a role extra rights while the app runs
        this.permissions = Collections.unmodifiableSet(permissions);
    }

    public boolean has(Permission permission) {
        return permissions.contains(permission);
    }

    /** The name shown in the menu header, e.g. "Booking counter". */
    public String getLabel() {
        return label;
    }
}
