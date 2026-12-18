package com.skynet.model;

import com.skynet.enums.FareClass;
import com.skynet.enums.TicketStatus;

import java.time.LocalDateTime;

public class Ticket implements Comparable<Ticket> {
    private static final String ID_PREFIX = "TKT-";

    private final String ticketId;
    private final int ticketNumber;
    private final Passenger passenger;
    private final String traveller;
    private final Flight flight;
    private final FareClass fareClass;
    private final double fare;
    private final LocalDateTime bookedAt;
    private TicketStatus status;
    private String seat;

    // passenger books and pays; traveller is the person who flies (the passenger or someone in their group)
    public Ticket(int ticketNumber, Passenger passenger, String traveller, Flight flight, FareClass fareClass,
                  double fare, TicketStatus status, String seat) {
        this(ID_PREFIX + ticketNumber, passenger, traveller, flight, fareClass, fare, status,
                LocalDateTime.now().withNano(0), seat);
    }

    public Ticket(String ticketId, Passenger passenger, String traveller, Flight flight, FareClass fareClass,
                  double fare, TicketStatus status, LocalDateTime bookedAt, String seat) {
        if (!ticketId.matches(ID_PREFIX + "\\d{1,9}")) {
            throw new IllegalArgumentException("Ticket ID " + ticketId + " should look like TKT-1001.");
        }
        this.ticketId = ticketId;
        this.ticketNumber = Integer.parseInt(ticketId.substring(ID_PREFIX.length()));
        this.passenger = passenger;
        this.traveller = traveller;
        this.flight = flight;
        this.fareClass = fareClass;
        this.fare = fare;
        this.status = status;
        this.bookedAt = bookedAt;
        this.seat = seat;
    }

    @Override
    public int compareTo(Ticket other) {
        int byTime = this.bookedAt.compareTo(other.bookedAt);
        if (byTime != 0) {
            return byTime;
        }
        return Integer.compare(this.ticketNumber, other.ticketNumber);
    }

    public boolean isActive() {
        return status != TicketStatus.CANCELLED;
    }

    public String getTraveller() {
        return traveller;
    }

    public String getTicketId() {
        return ticketId;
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

    public LocalDateTime getBookedAt() {
        return bookedAt;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
    }

    public String getSeat() {
        return seat;
    }

    public void setSeat(String seat) {
        this.seat = seat;
    }

    @Override
    public String toString() {
        String seatText = seat == null ? "no seat" : "seat " + seat;
        return String.format("%s  %s  %s  %s  %s  %s  %s", ticketId, traveller, flight.getFlightId(), flight.getRoute(),
                fareClass, seatText, status);
    }
}
