package com.skynet.service;

import com.skynet.enums.FareClass;
import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.SeatStatus;
import com.skynet.enums.TicketStatus;
import com.skynet.db.BookingRecord;
import com.skynet.exception.DatabaseException;
import com.skynet.exception.FlightOverbookedException;
import com.skynet.exception.InsufficientWalletBalanceException;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.SeatLayout;
import com.skynet.model.Ticket;
import com.skynet.repository.InMemoryAirlineStore;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Queue;

/**
 * The business rules: booking with seats, standby and promotion, cancelling with refunds, wallets
 * and the boarding order. The public methods are synchronized, so the booking-counter threads can
 * call them at the same time. Every change is saved through the store; if saving fails, the change
 * in memory is undone, so memory and MySQL always agree.
 */
public class BookingAndGateService {
    // a cancelled confirmed ticket gets 90% of its fare back
    private static final int REFUND_PERCENT = 90;
    // how many lines "Last activity" keeps
    private static final int MAX_ACTIVITY = 8;

    private final InMemoryAirlineStore store;
    private final TicketPriorityComparator comparator = new TicketPriorityComparator();

    // flight ID -> its standby tickets; the PriorityQueue keeps the best one at the head
    private final Map<String, PriorityQueue<Ticket>> standbyLists = new HashMap<>();

    // newest first; the oldest line is dropped when it is full
    private final Deque<String> recentActivity = new ArrayDeque<>();

    // the next IDs to hand out; refresh() moves them past the IDs already in use
    private int nextTicketNumber = 1001;
    private int nextPassengerNumber = 101;

    public BookingAndGateService(InMemoryAirlineStore store) {
        this.store = store;
    }

    /** Reads the latest data from the store and rebuilds the standby lists and ID counters from it. */
    public synchronized void refresh() {
        store.reload();
        standbyLists.clear();
        for (Ticket t : store.getAllTickets()) {
            nextTicketNumber = Math.max(nextTicketNumber, t.getTicketNumber() + 1);
            if (t.getStatus() == TicketStatus.STANDBY) {
                getStandbyQueue(t.getFlight().getFlightId()).add(t);
            }
        }
        for (Passenger p : store.getAllPassengers()) {
            if (p.getPassengerId().matches("P\\d{1,9}")) {
                int number = Integer.parseInt(p.getPassengerId().substring(1));
                nextPassengerNumber = Math.max(nextPassengerNumber, number + 1);
            }
        }
        giveSeatsToOldTickets();
    }

    /** Confirmed tickets booked before seat selection existed get the first free seat. */
    private void giveSeatsToOldTickets() {
        List<Ticket> seated = new ArrayList<>();
        for (Flight f : store.getAllFlights()) {
            for (Ticket t : store.getTicketsForFlight(f.getFlightId(), TicketStatus.CONFIRMED)) {
                String seat = t.getSeat() == null ? firstFreeSeat(f) : null;
                if (seat != null) {
                    t.setSeat(seat);
                    seated.add(t);
                }
            }
        }
        if (!seated.isEmpty()) {
            store.updateTickets(seated);
        }
    }

    /** The seat map for the booking screen. */
    public synchronized Map<String, SeatStatus> getSeatMap(String flightId) {
        return seatMap(getFlight(flightId));
    }

    /** Every seat with its status: all AVAILABLE first, then blocked and booked seats are marked. */
    private Map<String, SeatStatus> seatMap(Flight flight) {
        Map<String, SeatStatus> seats = new LinkedHashMap<>();
        for (String seat : SeatLayout.seatsFor(flight.getTotalSeats())) {
            seats.put(seat, SeatStatus.AVAILABLE);
        }
        for (String seat : flight.getBlockedSeats()) {
            seats.put(seat, SeatStatus.BLOCKED);
        }
        for (Ticket t : store.getTicketsForFlight(flight.getFlightId(), TicketStatus.CONFIRMED)) {
            if (t.getSeat() != null) {
                seats.put(t.getSeat(), SeatStatus.BOOKED);
            }
        }
        return seats;
    }

    /** The first AVAILABLE seat in A1, B1, ... order, or null if there is none. */
    private String firstFreeSeat(Flight flight) {
        for (Map.Entry<String, SeatStatus> e : seatMap(flight).entrySet()) {
            if (e.getValue() == SeatStatus.AVAILABLE) {
                return e.getKey();
            }
        }
        return null;
    }

    /** Admin: blocks a free seat so it cannot be sold, or unblocks a blocked one. */
    public synchronized String toggleSeatBlock(String flightId, String seatInput) {
        Flight flight = getFlight(flightId);
        String seat = SeatLayout.normalize(seatInput);
        SeatStatus status = seatMap(flight).get(seat);
        if (status == null) {
            throw new IllegalArgumentException("There is no seat " + seat + " on " + flight.getFlightId() + ".");
        }
        if (status == SeatStatus.BOOKED) {
            throw new IllegalStateException("Seat " + seat + " is booked. Cancel that ticket first.");
        }
        // block: the seat is taken out of the seats that can be sold
        if (status == SeatStatus.AVAILABLE) {
            if (!flight.reserveSeat()) {
                throw new IllegalStateException("Seat " + seat + " cannot be blocked: no free seats are counted.");
            }
            flight.blockSeat(seat);
            try {
                store.blockSeat(flight, seat);
            } catch (DatabaseException e) {
                flight.unblockSeat(seat);
                flight.releaseSeat();
                throw e;
            }
            log("Seat " + seat + " on " + flight.getFlightId() + " BLOCKED");
            return "Seat " + seat + " on " + flight.getFlightId() + " is now BLOCKED.";
        }
        // unblock: the seat can be sold again, and the best standby passenger gets it first
        flight.unblockSeat(seat);
        flight.releaseSeat();
        Ticket promoted = promoteFromStandby(flight, seat);
        try {
            store.unblockSeat(flight, seat, promoted);
        } catch (DatabaseException e) {
            undoPromotion(promoted);
            flight.reserveSeat();
            flight.blockSeat(seat);
            throw e;
        }
        log("Seat " + seat + " on " + flight.getFlightId() + " unblocked");
        String message = "Seat " + seat + " on " + flight.getFlightId() + " is now AVAILABLE.";
        if (promoted != null) {
            log(promoted.getTicketId() + " PROMOTED from standby");
            message += "\n  " + promoted.getPassenger().getName() + " moved from standby to CONFIRMED ("
                    + promoted.getTicketId() + ", seat " + seat + ").";
        }
        return message;
    }

    /** Adds a flight with every seat free. Flight IDs must be unique. */
    public synchronized Flight addFlight(String flightId, String source, String destination,
                                         int seats, double baseFare) {
        if (store.findFlight(flightId.trim().toUpperCase()) != null) {
            throw new IllegalArgumentException("Flight " + flightId + " already exists.");
        }
        Flight flight = new Flight(flightId, source, destination, seats, baseFare);
        store.addFlight(flight);
        log("Flight added: " + flight);
        return flight;
    }

    /** Registers a passenger with the next free ID (P101, P102, ...). */
    public synchronized Passenger registerPassenger(String name, LoyaltyTier tier, double wallet) {
        Passenger passenger = new Passenger("P" + nextPassengerNumber, name, tier, wallet);
        store.addPassenger(passenger);
        nextPassengerNumber++;
        log("Passenger registered: " + passenger);
        return passenger;
    }

    /** Books with the first free seat. */
    public synchronized Ticket bookTicket(String passengerId, String flightId, FareClass fareClass)
            throws FlightOverbookedException, InsufficientWalletBalanceException {
        return bookTicket(passengerId, flightId, fareClass, null);
    }

    /** seatChoice may be null: then the first free seat is given, or standby if the flight is full. */
    public synchronized Ticket bookTicket(String passengerId, String flightId, FareClass fareClass, String seatChoice)
            throws FlightOverbookedException, InsufficientWalletBalanceException {
        Passenger passenger = getPassenger(passengerId);
        Flight flight = getFlight(flightId);

        // one active ticket per passenger per flight
        if (store.hasActiveTicket(passenger.getPassengerId(), flight.getFlightId())) {
            throw new IllegalStateException(passenger.getName() + " already has a ticket on " + flight.getFlightId());
        }

        // checked for standby too, because a promoted passenger pays at that moment
        double fare = flight.getFare(fareClass);
        if (passenger.getWalletBalance() < fare) {
            throw new InsufficientWalletBalanceException(passenger.getName(), fare, passenger.getWalletBalance());
        }

        // check the chosen seat before anything is changed
        String seat = null;
        if (seatChoice != null) {
            seat = SeatLayout.normalize(seatChoice);
            SeatStatus status = seatMap(flight).get(seat);
            if (status == null) {
                throw new IllegalArgumentException("There is no seat " + seat + " on " + flight.getFlightId() + ".");
            }
            if (status != SeatStatus.AVAILABLE) {
                throw new IllegalStateException("Seat " + seat + " is " + status + ".");
            }
        }

        Ticket ticket;
        // a seat is free: pay and confirm now
        if (flight.reserveSeat()) {
            if (seat == null) {
                seat = firstFreeSeat(flight);
            }
            passenger.debit(fare);
            ticket = new Ticket(nextTicketNumber, passenger, flight, fareClass, fare, TicketStatus.CONFIRMED, seat);
            try {
                store.addTicket(ticket);
            } catch (DatabaseException e) {
                // MySQL refused: undo the payment and the seat, so memory matches the database
                passenger.credit(fare);
                flight.releaseSeat();
                throw e;
            }
            log(ticket.getTicketId() + " CONFIRMED for " + passenger.getName() + ", seat " + seat);
        } else {
            // the flight is full: join the standby list (no seat, not paid yet) if it has room
            PriorityQueue<Ticket> standby = getStandbyQueue(flight.getFlightId());
            if (standby.size() >= flight.getStandbyLimit()) {
                throw new FlightOverbookedException("Flight " + flight.getFlightId()
                        + " is overbooked: all seats and standby places are taken.");
            }
            ticket = new Ticket(nextTicketNumber, passenger, flight, fareClass, fare, TicketStatus.STANDBY, null);
            store.addTicket(ticket);
            standby.add(ticket);
            log(ticket.getTicketId() + " on STANDBY for " + passenger.getName());
        }
        nextTicketNumber++;
        return ticket;
    }

    /** Cancels a ticket. A confirmed ticket gets a 90% refund and its seat goes to the best standby passenger. */
    public synchronized String cancelTicket(String ticketId) {
        Ticket ticket = store.findTicket(ticketId.trim().toUpperCase());
        if (ticket == null) {
            throw new IllegalArgumentException("Ticket " + ticketId + " not found.");
        }
        if (!ticket.isActive()) {
            throw new IllegalStateException("Ticket " + ticket.getTicketId() + " is already cancelled.");
        }

        // a standby ticket was never paid, so there is nothing to refund
        if (ticket.getStatus() == TicketStatus.STANDBY) {
            ticket.setStatus(TicketStatus.CANCELLED);
            try {
                store.updateTickets(List.of(ticket));
            } catch (DatabaseException e) {
                ticket.setStatus(TicketStatus.STANDBY);
                throw e;
            }
            getStandbyQueue(ticket.getFlight().getFlightId()).remove(ticket);
            log(ticket.getTicketId() + " standby CANCELLED");
            return ticket.getTicketId() + " (standby) cancelled. Nothing to refund.";
        }

        // a confirmed ticket: refund, free the seat, then fill it from standby
        double refund = ticket.getFare() * REFUND_PERCENT / 100;
        ticket.getPassenger().credit(refund);
        ticket.getFlight().releaseSeat();
        ticket.setStatus(TicketStatus.CANCELLED);
        Ticket promoted = promoteFromStandby(ticket.getFlight(), ticket.getSeat());
        try {
            store.updateTickets(promoted == null ? List.of(ticket) : List.of(ticket, promoted));
        } catch (DatabaseException e) {
            undoCancel(ticket, refund, promoted);
            throw e;
        }
        log(String.format("%s CANCELLED, refund Rs.%,.2f", ticket.getTicketId(), refund));

        String message = String.format("%s cancelled. Refund Rs.%,.2f to %s.",
                ticket.getTicketId(), refund, ticket.getPassenger().getName());
        if (promoted != null) {
            log(promoted.getTicketId() + " PROMOTED from standby");
            message = message + "\n  " + promoted.getPassenger().getName() + " (" + promoted.getPassenger().getTier()
                    + ") moved from standby to CONFIRMED (" + promoted.getTicketId() + ", seat " + promoted.getSeat() + ").";
        }
        return message;
    }

    /** Gives the freed seat (or the first free seat) to the best standby passenger who can pay. */
    private Ticket promoteFromStandby(Flight flight, String freedSeat) {
        PriorityQueue<Ticket> standby = getStandbyQueue(flight.getFlightId());
        List<Ticket> skipped = new ArrayList<>();
        Ticket promoted = null;
        while (promoted == null && !standby.isEmpty()) {
            Ticket candidate = standby.poll();
            Passenger passenger = candidate.getPassenger();
            if (passenger.getWalletBalance() >= candidate.getFare() && flight.reserveSeat()) {
                passenger.debit(candidate.getFare());
                candidate.setStatus(TicketStatus.CONFIRMED);
                candidate.setSeat(freedSeat != null ? freedSeat : firstFreeSeat(flight));
                promoted = candidate;
            } else {
                skipped.add(candidate);
            }
        }
        // passengers who could not pay stay on the list for next time
        standby.addAll(skipped);
        return promoted;
    }

    /** Puts a promoted passenger back on standby (used when saving to MySQL failed). */
    private void undoPromotion(Ticket promoted) {
        if (promoted != null) {
            promoted.setStatus(TicketStatus.STANDBY);
            promoted.setSeat(null);
            promoted.getPassenger().credit(promoted.getFare());
            promoted.getFlight().releaseSeat();
            getStandbyQueue(promoted.getFlight().getFlightId()).add(promoted);
        }
    }

    /** Reverses a cancellation whose save failed. */
    private void undoCancel(Ticket ticket, double refund, Ticket promoted) {
        undoPromotion(promoted);
        ticket.setStatus(TicketStatus.CONFIRMED);
        ticket.getFlight().reserveSeat();
        ticket.getPassenger().debit(refund);
    }

    /** Adds money to a wallet and returns the new balance. */
    public synchronized double topUpWallet(String passengerId, double amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Top-up amount must be greater than zero.");
        }
        Passenger passenger = getPassenger(passengerId);
        store.updateWallet(passenger, passenger.getWalletBalance() + amount);
        log(String.format("Wallet top-up Rs.%,.2f for %s", amount, passenger.getName()));
        return passenger.getWalletBalance();
    }

    /** Admin: sets a wallet to an exact amount. */
    public synchronized Passenger setWalletBalance(String passengerId, double balance) {
        if (balance < 0) {
            throw new IllegalArgumentException("Wallet balance cannot be negative.");
        }
        Passenger passenger = getPassenger(passengerId);
        store.updateWallet(passenger, balance);
        log(String.format("Wallet of %s set to Rs.%,.2f", passenger.getName(), balance));
        return passenger;
    }

    /** Cancels the passenger's active tickets (so the seats go to standby passengers), then deletes the passenger. */
    public synchronized List<String> deletePassenger(String passengerId) {
        Passenger passenger = getPassenger(passengerId);
        List<String> messages = new ArrayList<>();
        for (Ticket t : store.getAllTickets()) {
            if (t.isActive() && t.getPassenger() == passenger) {
                messages.add(cancelTicket(t.getTicketId()));
            }
        }
        store.removePassenger(passenger.getPassengerId());
        log("Passenger deleted: " + passenger);
        messages.add("Deleted " + passenger + " and their ticket history.");
        return messages;
    }

    /** Optional instead of null: the caller has to handle "not found". */
    public synchronized Optional<Passenger> lookupPassenger(String passengerId) {
        return store.lookupPassenger(passengerId.trim().toUpperCase());
    }

    /** Bookings for the report; status and passengerId may be null (no filter). */
    public synchronized List<BookingRecord> findBookings(String status, String passengerId) {
        return store.findBookings(status, passengerId);
    }

    /** The standby list as a sorted copy (iterating a PriorityQueue does not give sorted order). */
    public synchronized List<Ticket> getStandbyList(String flightId) {
        List<Ticket> list = new ArrayList<>(getStandbyQueue(getFlight(flightId).getFlightId()));
        Collections.sort(list, comparator);
        return list;
    }

    /** Confirmed passengers in boarding order: tier, then class, then booking order. */
    public synchronized Queue<Ticket> getBoardingQueue(String flightId) {
        List<Ticket> confirmed = store.getTicketsForFlight(getFlight(flightId).getFlightId(), TicketStatus.CONFIRMED);
        Collections.sort(confirmed, comparator);
        return new LinkedList<>(confirmed);
    }

    public synchronized List<Flight> getAllFlights() {
        return store.getAllFlights();
    }

    public synchronized List<Passenger> getAllPassengers() {
        return store.getAllPassengers();
    }

    public synchronized List<Passenger> getRecentPassengers(int count) {
        return store.getRecentPassengers(count);
    }

    public synchronized List<Ticket> getAllTickets() {
        return store.getAllTickets();
    }

    public synchronized Ticket findTicket(String ticketId) {
        Ticket ticket = store.findTicket(ticketId.trim().toUpperCase());
        if (ticket == null) {
            throw new IllegalArgumentException("Ticket " + ticketId + " not found.");
        }
        return ticket;
    }

    public synchronized int getStandbyCount(String flightId) {
        return getStandbyQueue(getFlight(flightId).getFlightId()).size();
    }

    public synchronized List<String> getRecentActivity() {
        return new ArrayList<>(recentActivity);
    }

    public synchronized Flight findFlight(String flightId) {
        return store.findFlight(flightId.trim().toUpperCase());
    }

    /** Like findFlight, but stops with an error if the flight does not exist. */
    private Flight getFlight(String flightId) {
        Flight flight = store.findFlight(flightId.trim().toUpperCase());
        if (flight == null) {
            throw new IllegalArgumentException("Flight " + flightId + " not found.");
        }
        return flight;
    }

    /** Stops with an error if the passenger does not exist. */
    private Passenger getPassenger(String passengerId) {
        Passenger passenger = store.findPassenger(passengerId.trim().toUpperCase());
        if (passenger == null) {
            throw new IllegalArgumentException("Passenger " + passengerId + " not found.");
        }
        return passenger;
    }

    /** The standby queue of a flight, created empty the first time it is needed. */
    private PriorityQueue<Ticket> getStandbyQueue(String flightId) {
        PriorityQueue<Ticket> queue = standbyLists.get(flightId);
        if (queue == null) {
            queue = new PriorityQueue<>(comparator);
            standbyLists.put(flightId, queue);
        }
        return queue;
    }

    /** Adds a line to Last activity and drops the oldest line when there are too many. */
    private void log(String message) {
        recentActivity.addFirst(message);
        if (recentActivity.size() > MAX_ACTIVITY) {
            recentActivity.removeLast();
        }
    }
}
