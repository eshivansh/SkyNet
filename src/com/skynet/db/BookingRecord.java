package com.skynet.db;

import com.skynet.model.Ticket;

import java.time.LocalDateTime;

public class BookingRecord {
    private final String ticketId;
    private final String passengerName;
    private final String bookedBy;
    private final String tier;
    private final String flightId;
    private final String route;
    private final String fareClass;
    private final double fare;
    private final String status;
    private final LocalDateTime bookedAt;
    private final String seat;

    public BookingRecord(String ticketId, String passengerName, String bookedBy, String tier, String flightId, String route,
                         String fareClass, double fare, String status, LocalDateTime bookedAt, String seat) {
        this.ticketId = ticketId;
        this.passengerName = passengerName;
        this.bookedBy = bookedBy;
        this.tier = tier;
        this.flightId = flightId;
        this.route = route;
        this.fareClass = fareClass;
        this.fare = fare;
        this.status = status;
        this.bookedAt = bookedAt;
        this.seat = seat;
    }

    public BookingRecord(Ticket t) {
        this(t.getTicketId(), t.getTraveller(), t.getPassenger().getPassengerId(), t.getPassenger().getTier().name(),
                t.getFlight().getFlightId(), t.getFlight().getRoute(), t.getFareClass().name(), t.getFare(),
                t.getStatus().name(), t.getBookedAt(), t.getSeat());
    }

    public String getTicketId() {
        return ticketId;
    }

    // ID of the passenger who booked and paid
    public String getBookedBy() {
        return bookedBy;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public String getTier() {
        return tier;
    }

    public String getFlightId() {
        return flightId;
    }

    public String getRoute() {
        return route;
    }

    public String getFareClass() {
        return fareClass;
    }

    public double getFare() {
        return fare;
    }

    public String getStatus() {
        return status;
    }

    public LocalDateTime getBookedAt() {
        return bookedAt;
    }

    public String getSeat() {
        return seat;
    }
}
