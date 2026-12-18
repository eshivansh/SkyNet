package com.skynet.db;

import com.skynet.model.Flight;
import com.skynet.model.SeatHold;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class FlightDao {
    private static final String INSERT = "INSERT INTO flights (flight_id, source, destination, total_seats,"
            + " available_seats, base_fare, departure, duration_min, delay_min, cancelled)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SELECT_ALL = "SELECT * FROM flights ORDER BY departure";
    private static final String UPDATE = "UPDATE flights SET available_seats = ?, base_fare = ?, departure = ?,"
            + " delay_min = ?, cancelled = ? WHERE flight_id = ?";

    private static final String DELETE_EXPIRED_HOLDS = "DELETE FROM seat_holds WHERE expires_at <= ?";
    private static final String SELECT_HOLDS = "SELECT * FROM seat_holds WHERE flight_id = ?";
    private static final String UPSERT_HOLD = "REPLACE INTO seat_holds (flight_id, seat, passenger_id, expires_at)"
            + " VALUES (?, ?, ?, ?)";
    private static final String DELETE_HOLD = "DELETE FROM seat_holds WHERE flight_id = ? AND seat = ?";

    private final Connection connection;

    public FlightDao(Connection connection) {
        this.connection = connection;
    }

    public boolean insert(Flight flight) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(INSERT)) {
            ps.setString(1, flight.getFlightId());
            ps.setString(2, flight.getSource());
            ps.setString(3, flight.getDestination());
            ps.setInt(4, flight.getTotalSeats());
            ps.setInt(5, flight.getAvailableSeats());
            ps.setDouble(6, flight.getBaseFare());
            ps.setTimestamp(7, Timestamp.valueOf(flight.getDeparture()));
            ps.setInt(8, flight.getDurationMinutes());
            ps.setInt(9, flight.getDelayMinutes());
            ps.setBoolean(10, flight.isCancelled());
            return ps.executeUpdate() == 1;
        }
    }

    public List<Flight> findAll() throws SQLException {
        List<Flight> flights = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ALL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Flight flight = new Flight(rs.getString("flight_id"), rs.getString("source"),
                        rs.getString("destination"), rs.getInt("total_seats"), rs.getDouble("base_fare"),
                        rs.getTimestamp("departure").toLocalDateTime(), rs.getInt("duration_min"));
                flight.setAvailableSeats(rs.getInt("available_seats"));
                flight.setDelayMinutes(rs.getInt("delay_min"));
                flight.setCancelled(rs.getBoolean("cancelled"));
                flights.add(flight);
            }
        }
        return flights;
    }

    public boolean update(Flight flight) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(UPDATE)) {
            ps.setInt(1, flight.getAvailableSeats());
            ps.setDouble(2, flight.getBaseFare());
            ps.setTimestamp(3, Timestamp.valueOf(flight.getDeparture()));
            ps.setInt(4, flight.getDelayMinutes());
            ps.setBoolean(5, flight.isCancelled());
            ps.setString(6, flight.getFlightId());
            return ps.executeUpdate() > 0;
        }
    }

    // expired holds are deleted first, so every app sees only live holds
    public List<SeatHold> findHolds(String flightId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(DELETE_EXPIRED_HOLDS)) {
            ps.setTimestamp(1, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();
        }
        List<SeatHold> holds = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT_HOLDS)) {
            ps.setString(1, flightId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    holds.add(new SeatHold(rs.getString("flight_id"), rs.getString("seat"),
                            rs.getString("passenger_id"), rs.getTimestamp("expires_at").toLocalDateTime()));
                }
            }
        }
        return holds;
    }

    public boolean saveHold(SeatHold hold) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(UPSERT_HOLD)) {
            ps.setString(1, hold.getFlightId());
            ps.setString(2, hold.getSeat());
            ps.setString(3, hold.getPassengerId());
            ps.setTimestamp(4, Timestamp.valueOf(hold.getExpiresAt()));
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteHold(String flightId, String seat) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(DELETE_HOLD)) {
            ps.setString(1, flightId);
            ps.setString(2, seat);
            return ps.executeUpdate() > 0;
        }
    }
}
