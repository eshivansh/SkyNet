package com.skynet.db;

import com.skynet.enums.FareClass;
import com.skynet.enums.TicketStatus;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;
import com.skynet.util.Pair;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads and writes the tickets table, plus the JOIN and GROUP BY queries for the bookings report. */
public class TicketDao {
    private static final String INSERT = "INSERT INTO tickets (ticket_id, passenger_id, flight_id, fare_class,"
            + " fare, status, booked_at, seat) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SELECT_ALL = "SELECT * FROM tickets ORDER BY ticket_id";
    private static final String UPDATE = "UPDATE tickets SET status = ?, seat = ? WHERE ticket_id = ?";
    // a NULL parameter means "no filter": (? IS NULL OR column = ?) is given the same value twice
    private static final String SELECT_BOOKINGS = "SELECT t.ticket_id, p.name, p.tier, f.flight_id,"
            + " f.source, f.destination, t.fare_class, t.fare, t.status, t.booked_at, t.seat"
            + " FROM tickets t"
            + " JOIN passengers p ON t.passenger_id = p.passenger_id"
            + " JOIN flights f ON t.flight_id = f.flight_id"
            + " WHERE (? IS NULL OR t.status = ?)"
            + " AND (? IS NULL OR t.passenger_id = ?)"
            + " ORDER BY t.ticket_id";
    private static final String COUNT_BY_STATUS = "SELECT status, COUNT(*) AS tickets, SUM(fare) AS total"
            + " FROM tickets GROUP BY status ORDER BY status";

    private final Connection connection;

    public TicketDao(Connection connection) {
        this.connection = connection;
    }

    public boolean insert(Ticket ticket) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(INSERT)) {
            ps.setString(1, ticket.getTicketId());
            ps.setString(2, ticket.getPassenger().getPassengerId());
            ps.setString(3, ticket.getFlight().getFlightId());
            ps.setString(4, ticket.getFareClass().name());
            ps.setDouble(5, ticket.getFare());
            ps.setString(6, ticket.getStatus().name());
            ps.setTime(7, Time.valueOf(ticket.getBookedAt().withNano(0)));
            ps.setString(8, ticket.getSeat());
            return ps.executeUpdate() == 1;
        }
    }

    /** Saves a changed status and seat (after a cancellation or a promotion from standby). */
    public boolean update(Ticket ticket) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(UPDATE)) {
            ps.setString(1, ticket.getStatus().name());
            ps.setString(2, ticket.getSeat());
            ps.setString(3, ticket.getTicketId());
            return ps.executeUpdate() > 0;
        }
    }

    /** A ticket row only holds IDs, so the passenger and flight objects are looked up in maps of the lists already loaded. */
    public List<Ticket> findAll(List<Passenger> passengers, List<Flight> flights) throws SQLException {
        Map<String, Passenger> passengersById = new HashMap<>();
        passengers.forEach(p -> passengersById.put(p.getPassengerId(), p));
        Map<String, Flight> flightsById = new HashMap<>();
        flights.forEach(f -> flightsById.put(f.getFlightId(), f));

        List<Ticket> tickets = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ALL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tickets.add(new Ticket(rs.getString("ticket_id"),
                        passengersById.get(rs.getString("passenger_id")),
                        flightsById.get(rs.getString("flight_id")),
                        FareClass.valueOf(rs.getString("fare_class")), rs.getDouble("fare"),
                        TicketStatus.valueOf(rs.getString("status")), rs.getTime("booked_at").toLocalTime(),
                        rs.getString("seat")));
            }
        }
        return tickets;
    }

    /** status and passengerId may be null (no filter). */
    public List<BookingRecord> findBookings(String status, String passengerId) throws SQLException {
        List<BookingRecord> records = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT_BOOKINGS)) {
            ps.setString(1, status);
            ps.setString(2, status);
            ps.setString(3, passengerId);
            ps.setString(4, passengerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    records.add(new BookingRecord(
                            rs.getString("ticket_id"),
                            rs.getString("name"),
                            rs.getString("tier"),
                            rs.getString("flight_id"),
                            rs.getString("source") + " -> " + rs.getString("destination"),
                            rs.getString("fare_class"),
                            rs.getDouble("fare"),
                            rs.getString("status"),
                            rs.getTime("booked_at").toLocalTime(),
                            rs.getString("seat")));
                }
            }
        }
        return records;
    }

    /** Number of tickets and money per status, added up by MySQL with GROUP BY. */
    public Map<String, Pair<Integer, Double>> summaryByStatus() throws SQLException {
        Map<String, Pair<Integer, Double>> summary = new LinkedHashMap<>();
        try (PreparedStatement ps = connection.prepareStatement(COUNT_BY_STATUS);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                summary.put(rs.getString("status"), new Pair<>(rs.getInt("tickets"), rs.getDouble("total")));
            }
        }
        return summary;
    }
}
