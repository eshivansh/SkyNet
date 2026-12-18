package com.skynet.model;

import com.skynet.enums.FareClass;

// one request from a travel agent to a counter; STOP ends a counter thread
public class BookingRequest {
    public static final BookingRequest STOP = new BookingRequest(null, null, null);

    private final String passengerId;
    private final String flightId;
    private final FareClass fareClass;

    public BookingRequest(String passengerId, String flightId, FareClass fareClass) {
        this.passengerId = passengerId;
        this.flightId = flightId;
        this.fareClass = fareClass;
    }

    public boolean isStopSignal() {
        return this == STOP;
    }

    public String getPassengerId() {
        return passengerId;
    }

    public String getFlightId() {
        return flightId;
    }

    public FareClass getFareClass() {
        return fareClass;
    }

    @Override
    public String toString() {
        if (isStopSignal()) {
            return "STOP";
        }
        return passengerId + " -> " + flightId + " " + fareClass;
    }
}
