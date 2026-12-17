package com.skynet.db;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

/** Creates the MySQL tables when they are missing and upgrades tables made by older versions of the app. */
public final class SchemaManager {
    public static final List<String> TABLES = Arrays.asList("flights", "passengers", "tickets", "blocked_seats");

    private static final String CREATE_FLIGHTS = "CREATE TABLE IF NOT EXISTS flights ("
            + " flight_id VARCHAR(10) PRIMARY KEY,"
            + " source VARCHAR(50) NOT NULL,"
            + " destination VARCHAR(50) NOT NULL,"
            + " total_seats INT NOT NULL,"
            + " available_seats INT NOT NULL,"
            + " base_fare DECIMAL(10, 2) NOT NULL)";

    private static final String CREATE_PASSENGERS = "CREATE TABLE IF NOT EXISTS passengers ("
            + " passenger_id VARCHAR(10) PRIMARY KEY,"
            + " name VARCHAR(100) NOT NULL,"
            + " tier VARCHAR(10) NOT NULL,"
            + " wallet_balance DECIMAL(12, 2) NOT NULL)";

    // ON DELETE CASCADE: deleting a passenger or a flight also deletes its tickets
    private static final String CREATE_TICKETS = "CREATE TABLE IF NOT EXISTS tickets ("
            + " ticket_id VARCHAR(15) PRIMARY KEY,"
            + " passenger_id VARCHAR(10) NOT NULL,"
            + " flight_id VARCHAR(10) NOT NULL,"
            + " fare_class VARCHAR(10) NOT NULL,"
            + " fare DECIMAL(10, 2) NOT NULL,"
            + " status VARCHAR(10) NOT NULL,"
            + " booked_at TIME NOT NULL,"
            + " seat VARCHAR(4) NULL,"
            + " FOREIGN KEY (passenger_id) REFERENCES passengers (passenger_id) ON DELETE CASCADE,"
            + " FOREIGN KEY (flight_id) REFERENCES flights (flight_id) ON DELETE CASCADE)";

    // one row per seat the admin blocked
    private static final String CREATE_BLOCKED_SEATS = "CREATE TABLE IF NOT EXISTS blocked_seats ("
            + " flight_id VARCHAR(10) NOT NULL,"
            + " seat VARCHAR(4) NOT NULL,"
            + " PRIMARY KEY (flight_id, seat),"
            + " FOREIGN KEY (flight_id) REFERENCES flights (flight_id) ON DELETE CASCADE)";

    private SchemaManager() {
    }

    /** Safe to run on every start: CREATE TABLE IF NOT EXISTS leaves existing tables and their data alone. */
    public static void createTables(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(CREATE_FLIGHTS);
            statement.executeUpdate(CREATE_PASSENGERS);
            statement.executeUpdate(CREATE_TICKETS);
            statement.executeUpdate(CREATE_BLOCKED_SEATS);
            // tickets tables made before seat selection have no seat column yet
            try (ResultSet rs = connection.getMetaData().getColumns(connection.getCatalog(), null, "tickets", "seat")) {
                if (!rs.next()) {
                    statement.executeUpdate("ALTER TABLE tickets ADD COLUMN seat VARCHAR(4) NULL");
                }
            }
        }
    }

    /** Rows in one table. A table name cannot be a ? parameter, so it is checked against TABLES first. */
    public static int countRows(Connection connection, String table) throws SQLException {
        if (!TABLES.contains(table)) {
            throw new IllegalArgumentException("Unknown table " + table);
        }
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    /** Empties every table. Child tables go first, so no foreign key is broken. */
    public static void clearTables(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM blocked_seats");
            statement.executeUpdate("DELETE FROM tickets");
            statement.executeUpdate("DELETE FROM passengers");
            statement.executeUpdate("DELETE FROM flights");
        }
    }
}
