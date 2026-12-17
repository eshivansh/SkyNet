package com.skynet.repository;

import com.skynet.db.BookingRecord;
import com.skynet.enums.TicketStatus;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Keeps flights, passengers and tickets in Java collections. JdbcAirlineStore extends it and also
 * saves every change in MySQL; without MySQL this class is used on its own.
 */
public class InMemoryAirlineStore {
    // passenger ID -> passenger, for fast lookup
    private final Map<String, Passenger> passengers = new HashMap<>();
    // passengers in the order they were registered
    private final List<Passenger> passengerList = new ArrayList<>();
    // TreeMap keeps the flights sorted by ID
    private final Map<String, Flight> flights = new TreeMap<>();
    // LinkedHashMap keeps the tickets in booking order
    private final Map<String, Ticket> tickets = new LinkedHashMap<>();

    public void addFlight(Flight flight) {
        flights.put(flight.getFlightId(), flight);
    }

    public Flight findFlight(String flightId) {
        return flights.get(flightId);
    }

    public List<Flight> getAllFlights() {
        return new ArrayList<>(flights.values());
    }

    public void addPassenger(Passenger passenger) {
        passengers.put(passenger.getPassengerId(), passenger);
        passengerList.add(passenger);
    }

    public Passenger findPassenger(String passengerId) {
        return passengers.get(passengerId);
    }

    public Optional<Passenger> lookupPassenger(String passengerId) {
        return Optional.ofNullable(passengers.get(passengerId));
    }

    /** Sets the wallet to newBalance by adding the difference. */
    public void updateWallet(Passenger passenger, double newBalance) {
        passenger.credit(newBalance - passenger.getWalletBalance());
    }

    /** Also forgets the passenger's tickets, like ON DELETE CASCADE does in MySQL. */
    public void removePassenger(String passengerId) {
        passengerList.remove(passengers.remove(passengerId));
        tickets.values().removeIf(t -> t.getPassenger().getPassengerId().equals(passengerId));
    }

    /** A copy, filled with a ListIterator, so callers cannot change the store's own list. */
    public List<Passenger> getAllPassengers() {
        List<Passenger> result = new ArrayList<>();
        ListIterator<Passenger> it = passengerList.listIterator();
        while (it.hasNext()) {
            result.add(it.next());
        }
        return result;
    }

    /** The most recently registered passengers, newest first (the ListIterator walks backwards). */
    public List<Passenger> getRecentPassengers(int count) {
        List<Passenger> result = new ArrayList<>();
        ListIterator<Passenger> it = passengerList.listIterator(passengerList.size());
        while (it.hasPrevious() && result.size() < count) {
            result.add(it.previous());
        }
        return result;
    }

    public void addTicket(Ticket ticket) {
        tickets.put(ticket.getTicketId(), ticket);
    }

    /** Called after tickets changed status or seat. The objects are already changed; the JDBC store saves them. */
    public void updateTickets(List<Ticket> changed) {
        for (Ticket ticket : changed) {
            tickets.put(ticket.getTicketId(), ticket);
        }
    }

    public Ticket findTicket(String ticketId) {
        return tickets.get(ticketId);
    }

    public List<Ticket> getAllTickets() {
        return new ArrayList<>(tickets.values());
    }

    /** The tickets of one flight that have one status. */
    public List<Ticket> getTicketsForFlight(String flightId, TicketStatus status) {
        List<Ticket> result = new ArrayList<>();
        Iterator<Ticket> it = tickets.values().iterator();
        while (it.hasNext()) {
            Ticket ticket = it.next();
            if (ticket.getFlight().getFlightId().equals(flightId) && ticket.getStatus() == status) {
                result.add(ticket);
            }
        }
        return result;
    }

    /** status or passengerId null = no filter. */
    public List<BookingRecord> findBookings(String status, String passengerId) {
        List<BookingRecord> records = new ArrayList<>();
        for (Ticket t : tickets.values()) {
            if ((status == null || t.getStatus().name().equals(status))
                    && (passengerId == null || t.getPassenger().getPassengerId().equals(passengerId))) {
                records.add(new BookingRecord(t));
            }
        }
        return records;
    }

    /** Hooks for the JDBC store, which saves blocked seats in MySQL. */
    public void blockSeat(Flight flight, String seat) {
        // the blocked seat is already kept in the Flight object
    }

    public void unblockSeat(Flight flight, String seat, Ticket promoted) {
        // the change is already in the Flight and Ticket objects
    }

    /** Reads the data again. Nothing to do in memory; the JDBC store reloads it from MySQL. */
    public void reload() {
        // the data is already in memory
    }

    /**
     * Swaps in freshly loaded data. It fills the collections directly: calling addFlight() and the
     * other add methods here would make the JDBC store insert the same rows into MySQL again.
     */
    protected void replaceAll(List<Flight> newFlights, List<Passenger> newPassengers, List<Ticket> newTickets) {
        flights.clear();
        passengers.clear();
        passengerList.clear();
        tickets.clear();
        for (Flight f : newFlights) {
            flights.put(f.getFlightId(), f);
        }
        for (Passenger p : newPassengers) {
            passengers.put(p.getPassengerId(), p);
            passengerList.add(p);
        }
        for (Ticket t : newTickets) {
            tickets.put(t.getTicketId(), t);
        }
    }

    /** A passenger may hold only one active ticket per flight. */
    public boolean hasActiveTicket(String passengerId, String flightId) {
        Iterator<Ticket> it = tickets.values().iterator();
        while (it.hasNext()) {
            Ticket ticket = it.next();
            if (ticket.isActive()
                    && ticket.getPassenger().getPassengerId().equals(passengerId)
                    && ticket.getFlight().getFlightId().equals(flightId)) {
                return true;
            }
        }
        return false;
    }
}
