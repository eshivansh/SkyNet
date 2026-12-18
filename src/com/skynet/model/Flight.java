package com.skynet.model;

import com.skynet.enums.FareClass;
import com.skynet.enums.FlightStatus;

import java.time.LocalDateTime;

public class Flight {
    private static final int BOARDING_MINUTES = 30;

    private final String flightId;
    private final String source;
    private final String destination;
    private final int totalSeats;
    private final int durationMinutes;
    private double baseFare;
    private LocalDateTime departure;
    private int delayMinutes;
    private boolean cancelled;
    private int availableSeats;

    public Flight(String flightId, String source, String destination, int totalSeats, double baseFare,
                  LocalDateTime departure, int durationMinutes) {
        if (flightId == null || flightId.trim().isEmpty()) {
            throw new IllegalArgumentException("Flight ID cannot be empty.");
        }
        if (source.trim().equalsIgnoreCase(destination.trim())) {
            throw new IllegalArgumentException("Source and destination cannot be the same.");
        }
        if (totalSeats <= 0 || baseFare <= 0 || durationMinutes <= 0) {
            throw new IllegalArgumentException("Seats, fare and duration must be greater than zero.");
        }
        this.flightId = flightId.trim().toUpperCase();
        this.source = source.trim();
        this.destination = destination.trim();
        this.totalSeats = totalSeats;
        this.baseFare = baseFare;
        this.departure = departure;
        this.durationMinutes = durationMinutes;
        this.availableSeats = totalSeats;
    }

    public boolean reserveSeat() {
        synchronized (this) {
            if (availableSeats > 0) {
                availableSeats--;
                return true;
            }
            return false;
        }
    }

    public synchronized void releaseSeat() {
        if (availableSeats < totalSeats) {
            availableSeats++;
        }
    }

    public synchronized int getAvailableSeats() {
        return availableSeats;
    }

    public synchronized void setAvailableSeats(int availableSeats) {
        if (availableSeats < 0 || availableSeats > totalSeats) {
            throw new IllegalArgumentException("Available seats must be between 0 and " + totalSeats + ".");
        }
        this.availableSeats = availableSeats;
    }

    public int getBookedSeats() {
        return totalSeats - getAvailableSeats();
    }

    public double getFare(FareClass fareClass) {
        return baseFare * fareClass.getMultiplier();
    }

    // last 20% of the seats
    public boolean isAlmostFull() {
        return getAvailableSeats() * 5 <= totalSeats;
    }

    public int getStandbyLimit() {
        return totalSeats;
    }

    public LocalDateTime getActualDeparture() {
        return departure.plusMinutes(delayMinutes);
    }

    public LocalDateTime getArrival() {
        return getActualDeparture().plusMinutes(durationMinutes);
    }

    // derived from the clock, so the board is always current
    public FlightStatus getStatus(LocalDateTime now) {
        if (cancelled) {
            return FlightStatus.CANCELLED;
        }
        if (now.isAfter(getArrival())) {
            return FlightStatus.LANDED;
        }
        if (now.isAfter(getActualDeparture())) {
            return FlightStatus.DEPARTED;
        }
        if (now.isAfter(getActualDeparture().minusMinutes(BOARDING_MINUTES))) {
            return FlightStatus.BOARDING;
        }
        return delayMinutes > 0 ? FlightStatus.DELAYED : FlightStatus.ON_TIME;
    }

    // sales close when boarding starts
    public boolean isBookable() {
        return !cancelled && LocalDateTime.now().isBefore(getActualDeparture().minusMinutes(BOARDING_MINUTES));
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

    public String getRoute() {
        return source + " -> " + destination;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    public double getBaseFare() {
        return baseFare;
    }

    public void setBaseFare(double baseFare) {
        if (baseFare <= 0) {
            throw new IllegalArgumentException("Fare must be greater than zero.");
        }
        this.baseFare = baseFare;
    }

    public LocalDateTime getDeparture() {
        return departure;
    }

    public void setDeparture(LocalDateTime departure) {
        this.departure = departure;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public int getDelayMinutes() {
        return delayMinutes;
    }

    public void setDelayMinutes(int delayMinutes) {
        if (delayMinutes < 0) {
            throw new IllegalArgumentException("Delay cannot be negative.");
        }
        this.delayMinutes = delayMinutes;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public String toString() {
        return flightId + " (" + getRoute() + ")";
    }
}
