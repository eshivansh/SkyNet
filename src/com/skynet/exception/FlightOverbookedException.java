package com.skynet.exception;

// checked: no seat and no standby place left
public class FlightOverbookedException extends Exception {
    public FlightOverbookedException(String message) {
        super(message);
    }
}
