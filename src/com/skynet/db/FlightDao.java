package com.skynet.db;

import com.skynet.model.Flight;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads and writes the flights and blocked_seats tables. Every query is a PreparedStatement:
 * the values are sent separately from the SQL text.
 */
public class FlightDao implements CrudDao<Flight, String> {
    private static final String INSERT = "INSERT INTO flights (flight_id, source, destination, total_seats,"
            + " available_seats, base_fare) VALUES (?, ?, ?, ?, ?, ?)";
    private static final String SELECT_ONE = "SELECT * FROM flights WHERE flight_id = ?";
    private static final String SELECT_ALL = "SELECT * FROM flights ORDER BY flight_id";
    private static final String UPDATE = "UPDATE flights SET source = ?, destination = ?, total_seats = ?,"
            + " available_seats = ?, base_fare = ? WHERE flight_id = ?";
    private static final String DELETE = "DELETE FROM flights WHERE flight_id = ?";

    private static final String SELECT_BLOCKED = "SELECT flight_id, seat FROM blocked_seats";
    private static final String INSERT_BLOCKED = "INSERT INTO blocked_seats (flight_id, seat) VALUES (?, ?)";
    private static final String DELETE_BLOCKED = "DELETE FROM blocked_seats WHERE flight_id = ? AND seat = ?";

    private final Connection connection;

    public FlightDao(Connection connection) {
        this.connection = connection;
    }

    @Override
    public boolean insert(Flight flight) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(INSERT)) {
            ps.setString(1, flight.getFlightId());
            ps.setString(2, flight.getSource());
            ps.setString(3, flight.getDestination());
            ps.setInt(4, flight.getTotalSeats());
            ps.setInt(5, flight.getAvailableSeats());
            ps.setDouble(6, flight.getBaseFare());
            return ps.executeUpdate() == 1;
        }
    }

    @Override
    public Optional<Flight> findById(String flightId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ONE)) {
            ps.setString(1, flightId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        }
    }

    @Override
    public List<Flight> findAll() throws SQLException {
        List<Flight> flights = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ALL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                flights.add(mapRow(rs));
            }
        }
        return flights;
    }

    @Override
    public boolean update(Flight flight) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(UPDATE)) {
            ps.setString(1, flight.getSource());
            ps.setString(2, flight.getDestination());
            ps.setInt(3, flight.getTotalSeats());
            ps.setInt(4, flight.getAvailableSeats());
            ps.setDouble(5, flight.getBaseFare());
            ps.setString(6, flight.getFlightId());
            return ps.executeUpdate() > 0;
        }
    }

    @Override
    public boolean delete(String flightId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(DELETE)) {
            ps.setString(1, flightId);
            return ps.executeUpdate() > 0;
        }
    }

    /** flight ID -> its blocked seats */
    public Map<String, List<String>> findBlockedSeats() throws SQLException {
        Map<String, List<String>> blocked = new HashMap<>();
        try (PreparedStatement ps = connection.prepareStatement(SELECT_BLOCKED);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                blocked.computeIfAbsent(rs.getString("flight_id"), id -> new ArrayList<>()).add(rs.getString("seat"));
            }
        }
        return blocked;
    }

    public boolean insertBlockedSeat(String flightId, String seat) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(INSERT_BLOCKED)) {
            ps.setString(1, flightId);
            ps.setString(2, seat);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean deleteBlockedSeat(String flightId, String seat) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(DELETE_BLOCKED)) {
            ps.setString(1, flightId);
            ps.setString(2, seat);
            return ps.executeUpdate() > 0;
        }
    }

    /** Turns the current ResultSet row into a Flight object. */
    private Flight mapRow(ResultSet rs) throws SQLException {
        return new Flight(rs.getString("flight_id"), rs.getString("source"), rs.getString("destination"),
                rs.getInt("total_seats"), rs.getDouble("base_fare"), rs.getInt("available_seats"));
    }
}
