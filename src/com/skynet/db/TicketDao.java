package com.skynet.db;

import com.skynet.enums.FareClass;
import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.TicketStatus;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TicketDao {
    private static final String INSERT = "INSERT INTO tickets (ticket_id, passenger_id, flight_id, fare_class,"
            + " fare, status, booked_at, seat, traveller) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SELECT_ALL = "SELECT * FROM tickets ORDER BY booked_at, ticket_id";
    private static final String UPDATE = "UPDATE tickets SET status = ?, seat = ? WHERE ticket_id = ?";
    // JOIN adds passenger and flight details to each ticket
    private static final String SELECT_BOOKINGS = "SELECT t.ticket_id, t.traveller, t.passenger_id, p.total_spent, f.flight_id,"
            + " f.source, f.destination, t.fare_class, t.fare, t.status, t.booked_at, t.seat"
            + " FROM tickets t"
            + " JOIN passengers p ON t.passenger_id = p.passenger_id"
            + " JOIN flights f ON t.flight_id = f.flight_id"
            + " WHERE (? IS NULL OR t.status = ?)"
            + " ORDER BY t.booked_at, t.ticket_id";
    private static final String SUMMARY = "SELECT status, COUNT(*) AS tickets, SUM(fare) AS total"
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
            ps.setTimestamp(7, Timestamp.valueOf(ticket.getBookedAt()));
            ps.setString(8, ticket.getSeat());
            ps.setString(9, ticket.getTraveller());
            return ps.executeUpdate() == 1;
        }
    }

    public boolean update(Ticket ticket) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(UPDATE)) {
            ps.setString(1, ticket.getStatus().name());
            ps.setString(2, ticket.getSeat());
            ps.setString(3, ticket.getTicketId());
            return ps.executeUpdate() > 0;
        }
    }

    public List<Ticket> findAll(List<Passenger> passengers, List<Flight> flights) throws SQLException {
        Map<String, Passenger> passengersById = new HashMap<>();
        for (Passenger p : passengers) {
            passengersById.put(p.getPassengerId(), p);
        }
        Map<String, Flight> flightsById = new HashMap<>();
        for (Flight f : flights) {
            flightsById.put(f.getFlightId(), f);
        }
        List<Ticket> tickets = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ALL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tickets.add(new Ticket(rs.getString("ticket_id"),
                        passengersById.get(rs.getString("passenger_id")), rs.getString("traveller"),
                        flightsById.get(rs.getString("flight_id")),
                        FareClass.valueOf(rs.getString("fare_class")), rs.getDouble("fare"),
                        TicketStatus.valueOf(rs.getString("status")),
                        rs.getTimestamp("booked_at").toLocalDateTime(), rs.getString("seat")));
            }
        }
        return tickets;
    }

    public List<BookingRecord> findBookings(TicketStatus status) throws SQLException {
        String statusText = status == null ? null : status.name();
        List<BookingRecord> records = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT_BOOKINGS)) {
            ps.setString(1, statusText);
            ps.setString(2, statusText);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    records.add(new BookingRecord(rs.getString("ticket_id"), rs.getString("traveller"), rs.getString("passenger_id"),
                            LoyaltyTier.forSpend(rs.getDouble("total_spent")).name(), rs.getString("flight_id"),
                            rs.getString("source") + " -> " + rs.getString("destination"),
                            rs.getString("fare_class"), rs.getDouble("fare"), rs.getString("status"),
                            rs.getTimestamp("booked_at").toLocalDateTime(), rs.getString("seat")));
                }
            }
        }
        return records;
    }

    public List<String> summaryByStatus() throws SQLException {
        List<String> lines = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SUMMARY);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                lines.add(String.format("%-10s %3d tickets  Rs.%,.2f", rs.getString("status"),
                        rs.getInt("tickets"), rs.getDouble("total")));
            }
        }
        return lines;
    }
}
