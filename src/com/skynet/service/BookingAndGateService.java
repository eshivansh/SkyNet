package com.skynet.service;

import com.skynet.db.BookingRecord;
import com.skynet.enums.FareClass;
import com.skynet.enums.FlightStatus;
import com.skynet.enums.TicketStatus;
import com.skynet.exception.FlightOverbookedException;
import com.skynet.exception.InsufficientWalletBalanceException;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.SeatHold;
import com.skynet.model.SeatLayout;
import com.skynet.model.Ticket;
import com.skynet.repository.InMemoryAirlineStore;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Set;

// all booking rules; methods are synchronized because the live board thread reads while bookings change
public class BookingAndGateService {
    private static final int REFUND_PERCENT = 90;
    private static final int LATE_REFUND_PERCENT = 50;
    public static final int MAX_TRAVELLERS = 9;
    public static final double MAX_TOP_UP = 1_000_000;
    private static final int MAX_ACTIVITY = 50;

    private final InMemoryAirlineStore store;
    private final TicketPriorityComparator comparator = new TicketPriorityComparator();
    private final Map<String, PriorityQueue<Ticket>> standbyLists = new HashMap<>();
    private final Deque<String> recentActivity = new ArrayDeque<>();
    private int nextTicketNumber = 1001;
    private int nextPassengerNumber = 101;

    public BookingAndGateService(InMemoryAirlineStore store) {
        this.store = store;
    }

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
            int number = Integer.parseInt(p.getPassengerId().substring(1));
            nextPassengerNumber = Math.max(nextPassengerNumber, number + 1);
        }
    }

    public synchronized String nextFlightId() {
        int highest = 100;
        for (Flight f : store.getAllFlights()) {
            try {
                highest = Math.max(highest, Integer.parseInt(f.getFlightId().substring(2)));
            } catch (NumberFormatException | StringIndexOutOfBoundsException e) {
                highest = Math.max(highest, 100);
            }
        }
        return "SN" + (highest + 1);
    }

    public synchronized String nextPassengerId() {
        return "P" + nextPassengerNumber;
    }

    // airlines open sales about a year ahead
    private static void checkSchedule(LocalDateTime departure) {
        if (departure.isAfter(LocalDateTime.now().plusDays(365))) {
            throw new IllegalArgumentException("Flights can be scheduled at most 365 days ahead.");
        }
    }

    public synchronized Flight addFlight(String flightId, String source, String destination, int seats,
                                         double baseFare, LocalDateTime departure, int durationMinutes) {
        checkSchedule(departure);
        if (store.findFlight(flightId.trim().toUpperCase()) != null) {
            throw new IllegalArgumentException("Flight " + flightId + " already exists.");
        }
        Flight flight = new Flight(flightId, source, destination, seats, baseFare, departure, durationMinutes);
        store.addFlight(flight);
        log("Flight added: " + flight);
        return flight;
    }

    // everything is checked before the first change, so a bad value never leaves a half-updated flight
    public synchronized void updateFlight(Flight flight, LocalDateTime departure, int delayMinutes, double baseFare) {
        checkSchedule(departure);
        if (delayMinutes < 0 || delayMinutes > Flight.MAX_DELAY) {
            throw new IllegalArgumentException("Delay must be 0 to " + Flight.MAX_DELAY + " minutes.");
        }
        if (!(baseFare >= Flight.MIN_FARE && baseFare <= Flight.MAX_FARE)) {
            throw new IllegalArgumentException(String.format("Fare must be Rs.%,.0f to Rs.%,.0f.",
                    Flight.MIN_FARE, Flight.MAX_FARE));
        }
        flight.setDeparture(departure);
        flight.setDelayMinutes(delayMinutes);
        flight.setBaseFare(baseFare);
        store.updateFlight(flight);
        log("Flight updated: " + flight.getFlightId() + ", delay " + delayMinutes + " min");
    }

    public synchronized List<String> cancelFlight(Flight flight) {
        if (flight.isCancelled()) {
            throw new IllegalStateException(flight.getFlightId() + " is already cancelled.");
        }
        List<String> messages = new ArrayList<>();
        List<Ticket> changed = new ArrayList<>();
        for (Ticket t : store.getAllTickets()) {
            if (t.isActive() && t.getFlight() == flight) {
                if (t.getStatus() == TicketStatus.CONFIRMED) {
                    t.getPassenger().refund(t.getFare());
                    flight.releaseSeat();
                    messages.add(String.format("%s: full refund Rs.%,.2f to %s", t.getTicketId(), t.getFare(),
                            t.getPassenger().getName()));
                } else {
                    messages.add(t.getTicketId() + ": standby removed for " + t.getTraveller());
                }
                t.setStatus(TicketStatus.CANCELLED);
                changed.add(t);
            }
        }
        flight.setCancelled(true);
        store.updateFlight(flight);
        store.updateTickets(changed);
        getStandbyQueue(flight.getFlightId()).clear();
        log("Flight CANCELLED: " + flight.getFlightId());
        messages.add(flight.getFlightId() + " is cancelled.");
        return messages;
    }

    public synchronized Passenger registerPassenger(String name, double wallet, double totalSpent) {
        Passenger passenger = new Passenger("P" + nextPassengerNumber, name, wallet, totalSpent);
        store.addPassenger(passenger);
        nextPassengerNumber++;
        log("Passenger registered: " + passenger);
        return passenger;
    }

    public synchronized double quote(Passenger passenger, Flight flight, FareClass fareClass) {
        return priceSteps(passenger, flight, fareClass, null);
    }

    public synchronized List<String> fareBreakdown(Passenger passenger, Flight flight, FareClass fareClass) {
        List<String> lines = new ArrayList<>();
        priceSteps(passenger, flight, fareClass, lines);
        return lines;
    }

    // class fare, then seat demand, then days before departure, then the tier discount
    private double priceSteps(Passenger passenger, Flight flight, FareClass fareClass, List<String> lines) {
        double fare = flight.getFare(fareClass);
        step(lines, String.format("%s fare (%.0fx base)", fareClass, fareClass.getMultiplier()), fare);
        if (flight.isAlmostFull()) {
            fare = fare * 1.20;
            step(lines, "Few seats left +20%", fare);
        }
        long hoursLeft = Duration.between(LocalDateTime.now(), flight.getActualDeparture()).toHours();
        if (hoursLeft < 24) {
            fare = fare * 1.25;
            step(lines, "Last minute (under 24 h) +25%", fare);
        } else if (hoursLeft < 72) {
            fare = fare * 1.10;
            step(lines, "Within 3 days +10%", fare);
        } else if (hoursLeft >= 24 * 14) {
            fare = fare * 0.85;
            step(lines, "Early bird (14+ days) -15%", fare);
        } else if (hoursLeft >= 24 * 7) {
            fare = fare * 0.90;
            step(lines, "Booked a week ahead -10%", fare);
        }
        int discount = passenger.getTier().getDiscountPercent();
        if (discount > 0) {
            fare = fare * (100 - discount) / 100;
            step(lines, passenger.getTier() + " discount -" + discount + "%", fare);
        }
        return Math.round(fare * 100) / 100.0;
    }

    private static void step(List<String> lines, String label, double fare) {
        if (lines != null) {
            lines.add(String.format("%-32s Rs.%,10.2f", label, fare));
        }
    }

    public synchronized void checkCanBook(Passenger passenger, Flight flight, FareClass fareClass)
            throws FlightOverbookedException, InsufficientWalletBalanceException {
        checkCanBook(passenger, flight, fareClass, List.of(passenger.getName()));
    }

    // the whole group is checked before anything is booked, so a group is never half booked or half paid for
    public synchronized void checkCanBook(Passenger passenger, Flight flight, FareClass fareClass,
                                          List<String> travellers)
            throws FlightOverbookedException, InsufficientWalletBalanceException {
        if (travellers.isEmpty() || travellers.size() > MAX_TRAVELLERS) {
            throw new IllegalArgumentException("One booking can have 1 to " + MAX_TRAVELLERS + " travellers.");
        }
        if (!flight.isBookable()) {
            throw new IllegalStateException(flight.getFlightId() + " is " + flight.getStatus(LocalDateTime.now())
                    .getLabel().toLowerCase() + " and cannot be booked.");
        }
        Set<String> names = new HashSet<>();
        for (String name : travellers) {
            if (!Passenger.isValidName(name)) {
                throw new IllegalArgumentException(name + ": " + Passenger.NAME_RULE);
            }
            if (!names.add(name.trim().toLowerCase())) {
                throw new IllegalArgumentException(name + " is listed twice.");
            }
            if (store.hasActiveTicket(passenger.getPassengerId(), flight.getFlightId(), name)) {
                throw new IllegalStateException(name + " already has a ticket on " + flight.getFlightId() + ".");
            }
        }
        int needStandby = travellers.size() - freeSeats(flight, passenger.getPassengerId()).size();
        if (needStandby > 0 && getStandbyQueue(flight.getFlightId()).size() + needStandby > flight.getStandbyLimit()) {
            throw new FlightOverbookedException("Flight " + flight.getFlightId() + " has no room for "
                    + travellers.size() + " traveller(s): seats and standby places are taken.");
        }
        double fare = quote(passenger, flight, fareClass) * travellers.size();
        if (passenger.getWalletBalance() < fare) {
            throw new InsufficientWalletBalanceException(passenger.getName(), fare, passenger.getWalletBalance());
        }
    }

    public synchronized Ticket bookTicket(String passengerId, String flightId, FareClass fareClass)
            throws FlightOverbookedException, InsufficientWalletBalanceException {
        return bookTicket(getPassenger(passengerId), getFlight(flightId), fareClass, null);
    }

    public synchronized Ticket bookTicket(Passenger passenger, Flight flight, FareClass fareClass, String seatChoice)
            throws FlightOverbookedException, InsufficientWalletBalanceException {
        return bookTicket(passenger, passenger.getName(), flight, fareClass, seatChoice);
    }

    public synchronized Ticket bookTicket(Passenger passenger, String traveller, Flight flight, FareClass fareClass,
                                          String seatChoice)
            throws FlightOverbookedException, InsufficientWalletBalanceException {
        traveller = traveller.trim().replaceAll("\\s+", " ");
        checkCanBook(passenger, flight, fareClass, List.of(traveller));
        double fare = quote(passenger, flight, fareClass);
        String seat = null;
        if (seatChoice != null) {
            seat = SeatLayout.normalize(seatChoice);
            if (!SeatLayout.seatsFor(flight.getTotalSeats()).contains(seat)) {
                throw new IllegalArgumentException("There is no seat " + seat + " on " + flight.getFlightId() + ".");
            }
            if (getBookedSeats(flight).contains(seat)) {
                throw new IllegalStateException("Seat " + seat + " is already booked.");
            }
            if (getHeldSeats(flight, passenger.getPassengerId()).contains(seat)) {
                throw new IllegalStateException("Seat " + seat + " is held by another passenger. Choose another seat.");
            }
        }
        return issue(passenger, traveller, flight, fareClass, seat, fare);
    }

    // a whole group at one price per person, fixed before the first ticket (later seats must not raise it);
    // every seat is checked again first, so either all tickets are made or none
    public synchronized List<Ticket> bookGroup(Passenger passenger, Flight flight, FareClass fareClass,
                                               List<String> names, List<String> seats)
            throws FlightOverbookedException, InsufficientWalletBalanceException {
        List<String> travellers = new ArrayList<>();
        names.forEach(n -> travellers.add(n.trim().replaceAll("\\s+", " ")));
        checkCanBook(passenger, flight, fareClass, travellers);
        Set<String> taken = getBookedSeats(flight);
        taken.addAll(getHeldSeats(flight, passenger.getPassengerId()));
        Set<String> chosen = new HashSet<>();
        if (seats.size() != travellers.size()) {
            throw new IllegalArgumentException("Give one seat (or none) for each traveller.");
        }
        List<String> cabin = SeatLayout.seatsFor(flight.getTotalSeats());
        for (String seat : seats) {
            if (seat != null && !cabin.contains(seat)) {
                throw new IllegalArgumentException("There is no seat " + seat + " on " + flight.getFlightId() + ".");
            }
            if (seat != null && (taken.contains(seat) || !chosen.add(seat))) {
                throw new IllegalStateException("Seat " + seat + " was taken by someone else while you were choosing."
                        + " Nothing was booked. Please choose again.");
            }
        }
        double fare = quote(passenger, flight, fareClass);
        List<Ticket> tickets = new ArrayList<>();
        for (int i = 0; i < travellers.size(); i++) {
            tickets.add(issue(passenger, travellers.get(i), flight, fareClass, seats.get(i), fare));
        }
        return tickets;
    }

    private Ticket issue(Passenger passenger, String traveller, Flight flight, FareClass fareClass, String seat,
                         double fare) throws FlightOverbookedException {
        fillFromStandby(flight);
        Ticket ticket;
        // seat free: pay now; no free seat: standby, paid only if promoted
        if (seat == null) {
            seat = firstFreeSeat(flight, passenger.getPassengerId());
        }
        if (seat != null && flight.reserveSeat()) {
            store.removeHold(flight.getFlightId(), seat);
            passenger.pay(fare);
            ticket = new Ticket(nextTicketNumber, passenger, traveller, flight, fareClass, fare, TicketStatus.CONFIRMED, seat);
            store.addTicket(ticket);
            log(ticket.getTicketId() + " CONFIRMED for " + traveller + ", seat " + seat);
        } else {
            PriorityQueue<Ticket> standby = getStandbyQueue(flight.getFlightId());
            if (standby.size() >= flight.getStandbyLimit()) {
                throw new FlightOverbookedException("Flight " + flight.getFlightId()
                        + " is overbooked: all seats and standby places are taken.");
            }
            ticket = new Ticket(nextTicketNumber, passenger, traveller, flight, fareClass, fare, TicketStatus.STANDBY, null);
            store.addTicket(ticket);
            standby.add(ticket);
            log(ticket.getTicketId() + " on STANDBY for " + traveller);
        }
        nextTicketNumber++;
        return ticket;
    }

    public synchronized String cancelTicket(Ticket ticket) {
        if (!ticket.isActive()) {
            throw new IllegalStateException(ticket.getTicketId() + " is already cancelled.");
        }
        FlightStatus now = ticket.getFlight().getStatus(LocalDateTime.now());
        if (now == FlightStatus.BOARDING || now == FlightStatus.DEPARTED || now == FlightStatus.LANDED) {
            throw new IllegalStateException(ticket.getTicketId() + ": " + ticket.getFlight().getFlightId() + " is "
                    + now.getLabel().toLowerCase() + ", so the ticket can no longer be cancelled.");
        }
        if (ticket.getStatus() == TicketStatus.STANDBY) {
            ticket.setStatus(TicketStatus.CANCELLED);
            store.updateTickets(List.of(ticket));
            getStandbyQueue(ticket.getFlight().getFlightId()).remove(ticket);
            log(ticket.getTicketId() + " standby CANCELLED");
            return ticket.getTicketId() + " (standby) cancelled. Nothing to refund.";
        }

        double refund = ticket.getFare() * refundPercent(ticket.getFlight()) / 100;
        ticket.getPassenger().refund(refund);
        ticket.getFlight().releaseSeat();
        ticket.setStatus(TicketStatus.CANCELLED);
        Ticket promoted = promoteFromStandby(ticket.getFlight(), ticket.getSeat());
        store.updateTickets(promoted == null ? List.of(ticket) : List.of(ticket, promoted));
        log(String.format("%s CANCELLED, refund Rs.%,.2f", ticket.getTicketId(), refund));

        String message = String.format("%s (%s) cancelled. %d%% refund Rs.%,.2f to %s's wallet.",
                ticket.getTicketId(), ticket.getTraveller(), refundPercent(ticket.getFlight()), refund,
                ticket.getPassenger().getName());
        if (promoted != null) {
            log(promoted.getTicketId() + " PROMOTED from standby");
            message += "\n  " + promoted.getTraveller() + " (" + promoted.getPassenger().getTier()
                    + ") moved from standby to CONFIRMED (" + promoted.getTicketId() + ", seat "
                    + promoted.getSeat() + ").";
        }
        return message;
    }

    // free seats go to people already waiting on standby before anyone new (e.g. after a hold expired)
    private void fillFromStandby(Flight flight) {
        List<Ticket> changed = new ArrayList<>();
        while (!getStandbyQueue(flight.getFlightId()).isEmpty()
                && firstFreeSeat(flight, "") != null && flight.isBookable()) {
            Ticket promoted = promoteFromStandby(flight, null);
            if (promoted == null) {
                break;
            }
            changed.add(promoted);
            log(promoted.getTicketId() + " PROMOTED from standby");
        }
        if (!changed.isEmpty()) {
            store.updateTickets(changed);
        }
    }

    // 90% back up to 24 hours before departure, 50% after that; nothing once boarding starts
    public static int refundPercent(Flight flight) {
        boolean late = LocalDateTime.now().isAfter(flight.getActualDeparture().minusHours(24));
        return late ? LATE_REFUND_PERCENT : REFUND_PERCENT;
    }

    // best standby passenger who can pay gets the freed seat; the rest stay in the queue
    private Ticket promoteFromStandby(Flight flight, String freedSeat) {
        PriorityQueue<Ticket> standby = getStandbyQueue(flight.getFlightId());
        // tiers change as people spend, so the heap is rebuilt before the best passenger is taken
        List<Ticket> waiting = new ArrayList<>(standby);
        standby.clear();
        standby.addAll(waiting);
        List<Ticket> skipped = new ArrayList<>();
        Ticket promoted = null;
        while (promoted == null && !standby.isEmpty()) {
            Ticket candidate = standby.poll();
            Passenger passenger = candidate.getPassenger();
            if (passenger.getWalletBalance() >= candidate.getFare() && flight.reserveSeat()) {
                passenger.pay(candidate.getFare());
                candidate.setStatus(TicketStatus.CONFIRMED);
                candidate.setSeat(freedSeat != null ? freedSeat : firstFreeSeat(flight, passenger.getPassengerId()));
                promoted = candidate;
            } else {
                skipped.add(candidate);
            }
        }
        standby.addAll(skipped);
        return promoted;
    }

    public synchronized double topUpWallet(Passenger passenger, double amount) {
        if (amount <= 0 || amount > MAX_TOP_UP) {
            throw new IllegalArgumentException(String.format("Amount must be more than 0 and at most Rs.%,.0f.", MAX_TOP_UP));
        }
        passenger.topUp(amount);
        store.updatePassenger(passenger);
        // a passenger skipped on standby for low money may now get a free seat
        for (Ticket t : getTicketsOf(passenger, true)) {
            if (t.getStatus() == TicketStatus.STANDBY) {
                fillFromStandby(t.getFlight());
            }
        }
        log(String.format("Wallet top-up Rs.%,.2f for %s", amount, passenger.getName()));
        return passenger.getWalletBalance();
    }

    public synchronized List<String> deletePassenger(Passenger passenger) {
        List<String> messages = new ArrayList<>();
        List<Ticket> mine = getTicketsOf(passenger, true);
        for (Ticket t : mine) {
            FlightStatus status = t.getFlight().getStatus(LocalDateTime.now());
            if (status == FlightStatus.BOARDING || status == FlightStatus.DEPARTED) {
                throw new IllegalStateException(passenger.getName() + " has a ticket on " + t.getFlight().getFlightId()
                        + ", which is " + status.getLabel().toLowerCase() + ". Delete after it lands.");
            }
        }
        // standby first, so their own standby tickets are not promoted and charged while seats are freed
        mine.sort((a, b) -> Boolean.compare(a.getStatus() == TicketStatus.CONFIRMED, b.getStatus() == TicketStatus.CONFIRMED));
        for (Ticket t : mine) {
            getStandbyQueue(t.getFlight().getFlightId()).remove(t);
            if (t.getFlight().isBookable()) {
                messages.add(cancelTicket(t));
            }
        }
        store.removePassenger(passenger.getPassengerId());
        log("Passenger deleted: " + passenger);
        messages.add("Deleted " + passenger + ".");
        return messages;
    }

    public synchronized Set<String> getBookedSeats(Flight flight) {
        Set<String> booked = new HashSet<>();
        for (Ticket t : store.getTicketsForFlight(flight.getFlightId(), TicketStatus.CONFIRMED)) {
            booked.add(t.getSeat());
        }
        return booked;
    }

    // seats held for anyone except this passenger
    public synchronized Set<String> getHeldSeats(Flight flight, String passengerId) {
        Set<String> held = new HashSet<>();
        for (SeatHold h : store.getHolds(flight.getFlightId())) {
            if (!h.isFor(passengerId)) {
                held.add(h.getSeat());
            }
        }
        return held;
    }

    // a new booking starts by letting go of this passenger's old holds on the flight
    public synchronized void releaseHolds(Passenger passenger, Flight flight) {
        for (SeatHold h : store.getHolds(flight.getFlightId())) {
            if (h.isFor(passenger.getPassengerId())) {
                store.removeHold(flight.getFlightId(), h.getSeat());
            }
        }
    }

    // keeps the seat for this passenger for 15 minutes; one hold per traveller
    public synchronized SeatHold holdSeat(Passenger passenger, Flight flight, String seat) {
        if (getBookedSeats(flight).contains(seat) || getHeldSeats(flight, passenger.getPassengerId()).contains(seat)) {
            throw new IllegalStateException("Seat " + seat + " was just taken. Choose another seat.");
        }
        SeatHold hold = new SeatHold(flight.getFlightId(), seat, passenger.getPassengerId(),
                LocalDateTime.now().plusMinutes(SeatHold.HOLD_MINUTES).withNano(0));
        store.saveHold(hold);
        return hold;
    }

    // one ticket per traveller name per flight for each paying passenger
    public synchronized boolean hasTicket(Passenger passenger, Flight flight, String traveller) {
        return store.hasActiveTicket(passenger.getPassengerId(), flight.getFlightId(), traveller);
    }

    // seats not booked and not held for someone else
    public synchronized List<String> freeSeats(Flight flight, String passengerId) {
        List<String> free = new ArrayList<>(SeatLayout.seatsFor(flight.getTotalSeats()));
        free.removeAll(getBookedSeats(flight));
        free.removeAll(getHeldSeats(flight, passengerId));
        return free;
    }

    public synchronized String firstFreeSeat(Flight flight, String passengerId) {
        Set<String> taken = getBookedSeats(flight);
        taken.addAll(getHeldSeats(flight, passengerId));
        for (String seat : SeatLayout.seatsFor(flight.getTotalSeats())) {
            if (!taken.contains(seat)) {
                return seat;
            }
        }
        return null;
    }

    public synchronized List<Ticket> getTicketsOf(Passenger passenger, boolean activeOnly) {
        List<Ticket> result = new ArrayList<>();
        for (Ticket t : store.getAllTickets()) {
            if (t.getPassenger() == passenger && (!activeOnly || isOpen(t))) {
                result.add(t);
            }
        }
        return result;
    }

    public synchronized List<Ticket> getActiveTickets(TicketStatus status) {
        List<Ticket> result = new ArrayList<>();
        for (Ticket t : store.getAllTickets()) {
            if (isOpen(t) && (status == null || t.getStatus() == status)) {
                result.add(t);
            }
        }
        return result;
    }

    // a standby ticket ends when sales close; it was never paid, so nothing is refunded
    private static boolean isOpen(Ticket t) {
        return t.isActive() && (t.getStatus() != TicketStatus.STANDBY || t.getFlight().isBookable());
    }

    public synchronized List<Ticket> getStandbyList(Flight flight) {
        List<Ticket> list = new ArrayList<>(getStandbyQueue(flight.getFlightId()));
        Collections.sort(list, comparator);
        return list;
    }

    public synchronized Queue<Ticket> getBoardingQueue(Flight flight) {
        List<Ticket> confirmed = store.getTicketsForFlight(flight.getFlightId(), TicketStatus.CONFIRMED);
        Collections.sort(confirmed, comparator);
        return new LinkedList<>(confirmed);
    }

    public synchronized List<Flight> getAllFlights() {
        List<Flight> flights = store.getAllFlights();
        flights.sort((a, b) -> a.getActualDeparture().compareTo(b.getActualDeparture()));
        return flights;
    }

    public synchronized List<Flight> getBookableFlights() {
        List<Flight> result = new ArrayList<>();
        for (Flight f : getAllFlights()) {
            if (f.isBookable()) {
                result.add(f);
            }
        }
        return result;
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

    public synchronized List<BookingRecord> findBookings(TicketStatus status) {
        return store.findBookings(status);
    }

    public synchronized Passenger findPassenger(String passengerId) {
        return store.findPassenger(passengerId.trim().toUpperCase());
    }

    public synchronized Flight findFlight(String flightId) {
        return store.findFlight(flightId.trim().toUpperCase());
    }

    public synchronized List<String> getRecentActivity() {
        return new ArrayList<>(recentActivity);
    }

    private Flight getFlight(String flightId) {
        Flight flight = findFlight(flightId);
        if (flight == null) {
            throw new IllegalArgumentException("Flight " + flightId + " not found.");
        }
        return flight;
    }

    private Passenger getPassenger(String passengerId) {
        Passenger passenger = findPassenger(passengerId);
        if (passenger == null) {
            throw new IllegalArgumentException("Passenger " + passengerId + " not found.");
        }
        return passenger;
    }

    private PriorityQueue<Ticket> getStandbyQueue(String flightId) {
        PriorityQueue<Ticket> queue = standbyLists.get(flightId);
        if (queue == null) {
            queue = new PriorityQueue<>(comparator);
            standbyLists.put(flightId, queue);
        }
        return queue;
    }

    private void log(String message) {
        recentActivity.addFirst(message);
        if (recentActivity.size() > MAX_ACTIVITY) {
            recentActivity.removeLast();
        }
    }
}
