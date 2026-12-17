package com.skynet.db;

import com.skynet.enums.LoyaltyTier;
import com.skynet.model.Passenger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Reads and writes the passengers table. */
public class PassengerDao implements CrudDao<Passenger, String> {
    private static final String INSERT = "INSERT INTO passengers (passenger_id, name, tier, wallet_balance)"
            + " VALUES (?, ?, ?, ?)";
    private static final String SELECT_ONE = "SELECT * FROM passengers WHERE passenger_id = ?";
    private static final String SELECT_ALL = "SELECT * FROM passengers ORDER BY passenger_id";
    private static final String SELECT_BY_NAME = "SELECT * FROM passengers WHERE name = ?";
    private static final String UPDATE = "UPDATE passengers SET name = ?, tier = ?, wallet_balance = ?"
            + " WHERE passenger_id = ?";
    private static final String UPDATE_WALLET = "UPDATE passengers SET wallet_balance = ? WHERE passenger_id = ?";
    private static final String DELETE = "DELETE FROM passengers WHERE passenger_id = ?";

    private final Connection connection;

    public PassengerDao(Connection connection) {
        this.connection = connection;
    }

    @Override
    public boolean insert(Passenger passenger) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(INSERT)) {
            ps.setString(1, passenger.getPassengerId());
            ps.setString(2, passenger.getName());
            ps.setString(3, passenger.getTier().name());
            ps.setDouble(4, passenger.getWalletBalance());
            return ps.executeUpdate() == 1;
        }
    }

    @Override
    public Optional<Passenger> findById(String passengerId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ONE)) {
            ps.setString(1, passengerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        }
    }

    @Override
    public List<Passenger> findAll() throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT_ALL);
             ResultSet rs = ps.executeQuery()) {
            return mapRows(rs);
        }
    }

    @Override
    public boolean update(Passenger passenger) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(UPDATE)) {
            ps.setString(1, passenger.getName());
            ps.setString(2, passenger.getTier().name());
            ps.setDouble(3, passenger.getWalletBalance());
            ps.setString(4, passenger.getPassengerId());
            return ps.executeUpdate() > 0;
        }
    }

    /** Changes only the wallet column. */
    public boolean updateWallet(String passengerId, double newBalance) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(UPDATE_WALLET)) {
            ps.setDouble(1, newBalance);
            ps.setString(2, passengerId);
            return ps.executeUpdate() > 0;
        }
    }

    @Override
    public boolean delete(String passengerId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(DELETE)) {
            ps.setString(1, passengerId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * UNSAFE on purpose, for the SQL injection demo: the name is pasted into the SQL text,
     * so input like  x' OR '1'='1  changes what the query means.
     */
    public List<Passenger> findByNameUnsafe(String name) throws SQLException {
        String sql = "SELECT * FROM passengers WHERE name = '" + name + "'";
        System.out.println("   SQL sent: " + sql);
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            return mapRows(rs);
        }
    }

    /** The safe version: the name goes into a ? parameter and is always treated as plain text. */
    public List<Passenger> findByName(String name) throws SQLException {
        System.out.println("   SQL sent: " + SELECT_BY_NAME + "   with ? = \"" + name + "\"");
        try (PreparedStatement ps = connection.prepareStatement(SELECT_BY_NAME)) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return mapRows(rs);
            }
        }
    }

    /** Moves the cursor through every row and maps each one to a Passenger. */
    private List<Passenger> mapRows(ResultSet rs) throws SQLException {
        List<Passenger> passengers = new ArrayList<>();
        while (rs.next()) {
            passengers.add(mapRow(rs));
        }
        return passengers;
    }

    private Passenger mapRow(ResultSet rs) throws SQLException {
        return new Passenger(rs.getString("passenger_id"), rs.getString("name"),
                LoyaltyTier.valueOf(rs.getString("tier")), rs.getDouble("wallet_balance"));
    }
}
