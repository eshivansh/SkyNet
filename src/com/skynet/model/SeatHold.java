package com.skynet.model;

import java.time.LocalDateTime;

// a seat kept for one passenger while they decide; it ends at expiresAt
public class SeatHold {
    public static final int HOLD_MINUTES = 15;

    private final String flightId;
    private final String seat;
    private final String passengerId;
    private final LocalDateTime expiresAt;

    public SeatHold(String flightId, String seat, String passengerId, LocalDateTime expiresAt) {
        this.flightId = flightId;
        this.seat = seat;
        this.passengerId = passengerId;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired() {
        return !LocalDateTime.now().isBefore(expiresAt);
    }

    public boolean isFor(String passengerId) {
        return this.passengerId.equals(passengerId);
    }

    public String getFlightId() {
        return flightId;
    }

    public String getSeat() {
        return seat;
    }

    public String getPassengerId() {
        return passengerId;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }
}
