package com.skynet.model;

import com.skynet.enums.FareClass;
import com.skynet.enums.TicketStatus;

import java.time.LocalTime;

/**
 * One booking. A CONFIRMED ticket has a seat; a STANDBY ticket waits without one.
 * Tickets are Comparable: their natural order is the order they were booked in.
 */
public class Ticket implements Comparable<Ticket> {
    private static final String ID_PREFIX = "TKT-";

    private final String ticketId;
    // the 1001 in TKT-1001, used for ordering
    private final int ticketNumber;
    private final Passenger passenger;
    private final Flight flight;
    private final FareClass fareClass;
    private final double fare;
    // time only (no date), as stored in MySQL
    private final LocalTime bookedAt;
    private TicketStatus status;
    private String seat;

    /** A new booking made now. */
    public Ticket(int ticketNumber, Passenger passenger, Flight flight, FareClass fareClass,
                  double fare, TicketStatus status, String seat) {
        this(ID_PREFIX + ticketNumber, passenger, flight, fareClass, fare, status, LocalTime.now(), seat);
    }

    /** A ticket read back from MySQL; the ID must look like TKT-1001. */
    public Ticket(String ticketId, Passenger passenger, Flight flight, FareClass fareClass,
                  double fare, TicketStatus status, LocalTime bookedAt, String seat) {
        if (!ticketId.matches(ID_PREFIX + "\\d{1,9}")) {
            throw new IllegalArgumentException("Ticket ID " + ticketId + " should look like TKT-1001.");
        }
        this.ticketId = ticketId;
        this.ticketNumber = Integer.parseInt(ticketId.substring(ID_PREFIX.length()));
        this.passenger = passenger;
        this.flight = flight;
        this.fareClass = fareClass;
        this.fare = fare;
        this.status = status;
        this.bookedAt = bookedAt;
        this.seat = seat;
    }

    // Ticket numbers are given out in booking order. bookedAt has no date, so it cannot
    // order tickets that were booked on different days.
    @Override
    public int compareTo(Ticket other) {
        return Integer.compare(this.ticketNumber, other.ticketNumber);
    }

    /** Cancelled tickets stay as history but no longer count. */
    public boolean isActive() {
        return status != TicketStatus.CANCELLED;
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
    }

    public String getTicketId() {
        return ticketId;
    }

    /** The seat of a confirmed ticket; null while the ticket is on standby. */
    public String getSeat() {
        return seat;
    }

    public void setSeat(String seat) {
        this.seat = seat;
    }

    public int getTicketNumber() {
        return ticketNumber;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public Flight getFlight() {
        return flight;
    }

    public FareClass getFareClass() {
        return fareClass;
    }

    public double getFare() {
        return fare;
    }

    public LocalTime getBookedAt() {
        return bookedAt;
    }

    public TicketStatus getStatus() {
        return status;
    }

    @Override
    public String toString() {
        return ticketId + " " + passenger.getName() + " " + flight.getFlightId() + " " + fareClass + " " + status;
    }
}
