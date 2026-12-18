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

    public static final String ID_PATTERN = "SN\\d{3,4}";
    // every plane has the same cabin: 10 rows of seats A-F
    public static final int MAX_SEATS = 60;
    public static final int MAX_DURATION = 20 * 60;
    public static final int MAX_DELAY = 24 * 60;
    public static final double MIN_FARE = 500;
    public static final double MAX_FARE = 100_000;

    public Flight(String flightId, String source, String destination, int totalSeats, double baseFare,
                  LocalDateTime departure, int durationMinutes) {
        if (flightId == null || !flightId.trim().toUpperCase().matches(ID_PATTERN)) {
            throw new IllegalArgumentException("Flight ID must look like SN101.");
        }
        if (source.trim().equalsIgnoreCase(destination.trim())) {
            throw new IllegalArgumentException("Source and destination cannot be the same.");
        }
        if (totalSeats < 1 || totalSeats > MAX_SEATS || durationMinutes < 1 || durationMinutes > MAX_DURATION) {
            throw new IllegalArgumentException("Seats must be 1 to " + MAX_SEATS + " and duration 1 to "
                    + MAX_DURATION + " minutes.");
        }
        if (!(baseFare >= MIN_FARE && baseFare <= MAX_FARE)) {
            throw new IllegalArgumentException(String.format("Fare must be Rs.%,.0f to Rs.%,.0f.", MIN_FARE, MAX_FARE));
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

    // airlines overbook by about 10%, so standby is capped at a tenth of the seats (at least 3)
    public int getStandbyLimit() {
        return Math.max(3, totalSeats / 10);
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
        if (!(baseFare >= MIN_FARE && baseFare <= MAX_FARE)) {
            throw new IllegalArgumentException(String.format("Fare must be Rs.%,.0f to Rs.%,.0f.", MIN_FARE, MAX_FARE));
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
