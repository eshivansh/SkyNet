package com.skynet.enums;

/** What the seat map shows for one seat. */
public enum SeatStatus {
    AVAILABLE,  // free to book
    BOOKED,     // a CONFIRMED ticket has this seat
    BLOCKED     // the admin took it off sale
}
