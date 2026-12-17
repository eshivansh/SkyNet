package com.skynet.db;

import com.skynet.model.Ticket;

import java.time.LocalTime;

/** One row of the bookings report: a ticket joined with its passenger and flight. Plain data, no logic. */
public class BookingRecord {
    private final String ticketId;
    private final String passengerName;
    private final String tier;
    private final String flightId;
    private final String route;
    private final String fareClass;
    private final double fare;
    private final String status;
    private final LocalTime bookedAt;
    private final String seat;

    /** Built from a row of the JOIN query in TicketDao. */
    public BookingRecord(String ticketId, String passengerName, String tier, String flightId, String route,
                         String fareClass, double fare, String status, LocalTime bookedAt, String seat) {
        this.ticketId = ticketId;
        this.passengerName = passengerName;
        this.tier = tier;
        this.flightId = flightId;
        this.route = route;
        this.fareClass = fareClass;
        this.fare = fare;
        this.status = status;
        this.bookedAt = bookedAt;
        this.seat = seat;
    }

    /** The same row built from objects in memory, used when MySQL is not running. */
    public BookingRecord(Ticket t) {
        this(t.getTicketId(), t.getPassenger().getName(), t.getPassenger().getTier().name(),
                t.getFlight().getFlightId(), t.getFlight().getSource() + " -> " + t.getFlight().getDestination(),
                t.getFareClass().name(), t.getFare(), t.getStatus().name(), t.getBookedAt().withNano(0), t.getSeat());
    }

    public String getTicketId() {
        return ticketId;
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

    public String getSeat() {
        return seat;
    }

    public LocalTime getBookedAt() {
        return bookedAt;
    }
}
