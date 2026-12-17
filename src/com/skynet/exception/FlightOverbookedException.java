package com.skynet.exception;

/**
 * Checked exception: the flight has no free seat and its standby list is full too.
 * The caller must handle it (bookTicket prints "BOOKING FAILED").
 */
public class FlightOverbookedException extends Exception {
    public FlightOverbookedException(String message) {
        super(message);
    }
}
