package com.skynet.enums;

/**
 * One thing a role is allowed to do. Every menu item needs exactly one permission,
 * and RoleMenu checks it (through Session) before the item runs.
 */
public enum Permission {
    VIEW_FLIGHTS,       // see the list of flights
    MANAGE_FLIGHTS,     // add flights, block or unblock seats
    OWN_TICKETS,        // book, cancel and print the passenger's own tickets
    ALL_TICKETS,        // book, cancel and print tickets for any passenger
    VIEW_ALL_BOOKINGS,  // see the bookings of every passenger
    GATE_OPERATIONS,    // standby list and boarding order at the gate
    OWN_ACCOUNT,        // see and top up the passenger's own wallet
    PASSENGER_DESK,     // register and look up passengers
    TOP_UP_ANY_WALLET,  // add money to any passenger's wallet
    MANAGE_PASSENGERS,  // change a wallet, delete or search passengers
    REPORTS,            // activity log and the reports menu
    SYSTEM_TOOLS        // the thread and booking-counter demos
}
