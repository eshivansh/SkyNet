package com.skynet.repository;

import com.skynet.db.BookingRecord;
import com.skynet.enums.TicketStatus;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.SeatHold;
import com.skynet.model.Ticket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.TreeMap;

public class InMemoryAirlineStore {
    private final Map<String, Passenger> passengers = new HashMap<>();
    private final List<Passenger> passengerList = new ArrayList<>();
    private final Map<String, Flight> flights = new TreeMap<>();
    private final Map<String, Ticket> tickets = new LinkedHashMap<>();
    private final Map<String, SeatHold> holds = new HashMap<>();

    public void addFlight(Flight flight) {
        flights.put(flight.getFlightId(), flight);
    }

    public void updateFlight(Flight flight) {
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

    public void updatePassenger(Passenger passenger) {
        passengers.put(passenger.getPassengerId(), passenger);
    }

    public Passenger findPassenger(String passengerId) {
        return passengers.get(passengerId);
    }

    public void removePassenger(String passengerId) {
        passengerList.remove(passengers.remove(passengerId));
        tickets.values().removeIf(t -> t.getPassenger().getPassengerId().equals(passengerId));
    }

    public List<Passenger> getAllPassengers() {
        List<Passenger> result = new ArrayList<>();
        ListIterator<Passenger> it = passengerList.listIterator();
        while (it.hasNext()) {
            result.add(it.next());
        }
        return result;
    }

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

    public boolean hasActiveTicket(String passengerId, String flightId, String traveller) {
        for (Ticket ticket : tickets.values()) {
            if (ticket.isActive() && ticket.getPassenger().getPassengerId().equals(passengerId)
                    && ticket.getFlight().getFlightId().equals(flightId)
                    && ticket.getTraveller().equalsIgnoreCase(traveller)) {
                return true;
            }
        }
        return false;
    }

    public List<BookingRecord> findBookings(TicketStatus status) {
        List<BookingRecord> records = new ArrayList<>();
        for (Ticket t : tickets.values()) {
            if (status == null || t.getStatus() == status) {
                records.add(new BookingRecord(t));
            }
        }
        return records;
    }

    // live holds of one flight; expired ones are dropped here
    public List<SeatHold> getHolds(String flightId) {
        holds.values().removeIf(SeatHold::isExpired);
        List<SeatHold> result = new ArrayList<>();
        for (SeatHold h : holds.values()) {
            if (h.getFlightId().equals(flightId)) {
                result.add(h);
            }
        }
        return result;
    }

    public void saveHold(SeatHold hold) {
        holds.put(hold.getFlightId() + ":" + hold.getSeat(), hold);
    }

    public void removeHold(String flightId, String seat) {
        holds.remove(flightId + ":" + seat);
    }

    public void reload() {
    }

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
}
