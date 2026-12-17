package com.skynet.model;

import com.skynet.enums.FareClass;

import java.util.Set;
import java.util.TreeSet;

/**
 * A flight and its seats. availableSeats counts the seats that can still be sold:
 * booked seats and blocked seats are not in it.
 */
public class Flight {
    private final String flightId;
    private final String source;
    private final String destination;
    private final int totalSeats;
    private final double baseFare;
    private int availableSeats;
    // seat numbers such as "C1" that the admin took off sale
    private final Set<String> blockedSeats = new TreeSet<>();

    /** A new flight: every seat is free. */
    public Flight(String flightId, String source, String destination, int totalSeats, double baseFare) {
        if (flightId == null || flightId.trim().isEmpty()) {
            throw new IllegalArgumentException("Flight ID cannot be empty.");
        }
        if (source.trim().equalsIgnoreCase(destination.trim())) {
            throw new IllegalArgumentException("Source and destination cannot be the same.");
        }
        if (totalSeats <= 0 || baseFare <= 0) {
            throw new IllegalArgumentException("Seats and base fare must be greater than zero.");
        }
        this.flightId = flightId.trim().toUpperCase();
        this.source = source.trim();
        this.destination = destination.trim();
        this.totalSeats = totalSeats;
        this.baseFare = baseFare;
        this.availableSeats = totalSeats;
    }

    /** A flight read back from MySQL, where some seats are already taken. */
    public Flight(String flightId, String source, String destination, int totalSeats, double baseFare,
                  int availableSeats) {
        this(flightId, source, destination, totalSeats, baseFare);
        if (availableSeats < 0 || availableSeats > totalSeats) {
            throw new IllegalArgumentException("Available seats must be between 0 and " + totalSeats + ".");
        }
        this.availableSeats = availableSeats;
    }

    /** Takes one seat if any is left. Returns false when the flight is full. */
    public boolean reserveSeat() {
        // synchronized block: two booking counters must never sell the last seat twice
        synchronized (this) {
            if (availableSeats > 0) {
                availableSeats--;
                return true;
            }
            return false;
        }
    }

    /** Gives one seat back (a cancellation or an unblocked seat). */
    public synchronized void releaseSeat() {
        if (availableSeats < totalSeats) {
            availableSeats++;
        }
    }

    /** Blocked seats cannot be sold. They are not counted in availableSeats. */
    public synchronized Set<String> getBlockedSeats() {
        return new TreeSet<>(blockedSeats);
    }

    public synchronized void blockSeat(String seat) {
        blockedSeats.add(seat);
    }

    public synchronized void unblockSeat(String seat) {
        blockedSeats.remove(seat);
    }

    public synchronized int getAvailableSeats() {
        return availableSeats;
    }

    /** Seats that are sold or blocked. */
    public int getBookedSeats() {
        return totalSeats - getAvailableSeats();
    }

    /** Price of one ticket in this class. When 20% of the seats or fewer are left, it costs 20% more. */
    public double getFare(FareClass fareClass) {
        double fare = baseFare * fareClass.getMultiplier();
        if (getAvailableSeats() * 5 <= totalSeats) {
            fare = fare * 1.2;
        }
        return fare;
    }

    /** At most as many people on standby as the flight has seats. */
    public int getStandbyLimit() {
        return totalSeats;
    }

    public String getFlightId() {
        return flightId;
    }

    public String getSource() {
        return source;
    }

    public String getDestination() {
        return destination;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    public double getBaseFare() {
        return baseFare;
    }

    @Override
    public String toString() {
        return flightId + " (" + source + " -> " + destination + ")";
    }
}
