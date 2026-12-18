package com.skynet.db;

import com.skynet.model.Passenger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class PassengerDao {
    private static final String INSERT = "INSERT INTO passengers (passenger_id, name, total_spent, wallet_balance)"
            + " VALUES (?, ?, ?, ?)";
    private static final String SELECT_ALL = "SELECT * FROM passengers ORDER BY passenger_id";
    private static final String UPDATE = "UPDATE passengers SET name = ?, total_spent = ?, wallet_balance = ?"
            + " WHERE passenger_id = ?";
    private static final String DELETE = "DELETE FROM passengers WHERE passenger_id = ?";

    private final Connection connection;

    public PassengerDao(Connection connection) {
        this.connection = connection;
    }

    public boolean insert(Passenger passenger) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(INSERT)) {
            ps.setString(1, passenger.getPassengerId());
            ps.setString(2, passenger.getName());
            ps.setDouble(3, passenger.getTotalSpent());
            ps.setDouble(4, passenger.getWalletBalance());
            return ps.executeUpdate() == 1;
        }
    }

    public List<Passenger> findAll() throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ALL);
             ResultSet rs = ps.executeQuery()) {
            return mapRows(rs);
        }
    }

    public boolean update(Passenger passenger) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(UPDATE)) {
            ps.setString(1, passenger.getName());
            ps.setDouble(2, passenger.getTotalSpent());
            ps.setDouble(3, passenger.getWalletBalance());
            ps.setString(4, passenger.getPassengerId());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean delete(String passengerId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(DELETE)) {
            ps.setString(1, passengerId);
            return ps.executeUpdate() > 0;
        }
    }

    private List<Passenger> mapRows(ResultSet rs) throws SQLException {
        List<Passenger> passengers = new ArrayList<>();
        while (rs.next()) {
            passengers.add(new Passenger(rs.getString("passenger_id"), rs.getString("name"),
                    rs.getDouble("wallet_balance"), rs.getDouble("total_spent")));
        }
        return passengers;
    }
}
