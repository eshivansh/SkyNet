package com.skynet.model;

import com.skynet.enums.FareClass;

/**
 * One booking that a travel agent hands to a booking counter in the booking-counter simulation.
 * The special STOP request tells a counter thread that no more work will come.
 */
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

    /** Compared by reference (==): only the one STOP object is a stop signal. */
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
