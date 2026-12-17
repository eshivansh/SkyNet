package com.skynet.enums;

/** The life of a ticket: STANDBY can become CONFIRMED when a seat frees up; both can become CANCELLED. */
public enum TicketStatus {
    CONFIRMED,  // has a seat and was paid for
    STANDBY,    // waiting for a seat; paid only when promoted
    CANCELLED   // kept as history
}
