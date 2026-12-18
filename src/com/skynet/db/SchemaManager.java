package com.skynet.db;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public final class SchemaManager {
    private static final String CREATE_FLIGHTS = "CREATE TABLE IF NOT EXISTS flights ("
            + " flight_id VARCHAR(10) PRIMARY KEY,"
            + " source VARCHAR(50) NOT NULL,"
            + " destination VARCHAR(50) NOT NULL,"
            + " total_seats INT NOT NULL,"
            + " available_seats INT NOT NULL,"
            + " base_fare DECIMAL(10, 2) NOT NULL,"
            + " departure DATETIME NOT NULL,"
            + " duration_min INT NOT NULL,"
            + " delay_min INT NOT NULL DEFAULT 0,"
            + " cancelled BOOLEAN NOT NULL DEFAULT FALSE)";

    private static final String CREATE_PASSENGERS = "CREATE TABLE IF NOT EXISTS passengers ("
            + " passenger_id VARCHAR(10) PRIMARY KEY,"
            + " name VARCHAR(100) NOT NULL,"
            + " total_spent DECIMAL(12, 2) NOT NULL,"
            + " wallet_balance DECIMAL(12, 2) NOT NULL)";

    private static final String CREATE_TICKETS = "CREATE TABLE IF NOT EXISTS tickets ("
            + " ticket_id VARCHAR(15) PRIMARY KEY,"
            + " passenger_id VARCHAR(10) NOT NULL,"
            + " flight_id VARCHAR(10) NOT NULL,"
            + " fare_class VARCHAR(10) NOT NULL,"
            + " fare DECIMAL(10, 2) NOT NULL,"
            + " status VARCHAR(10) NOT NULL,"
            + " booked_at DATETIME NOT NULL,"
            + " seat VARCHAR(4) NULL,"
            + " traveller VARCHAR(40) NOT NULL,"
            + " FOREIGN KEY (passenger_id) REFERENCES passengers (passenger_id) ON DELETE CASCADE,"
            + " FOREIGN KEY (flight_id) REFERENCES flights (flight_id) ON DELETE CASCADE)";

    private static final String CREATE_SEAT_HOLDS = "CREATE TABLE IF NOT EXISTS seat_holds ("
            + " flight_id VARCHAR(10) NOT NULL,"
            + " seat VARCHAR(4) NOT NULL,"
            + " passenger_id VARCHAR(10) NOT NULL,"
            + " expires_at DATETIME NOT NULL,"
            + " PRIMARY KEY (flight_id, seat),"
            + " FOREIGN KEY (flight_id) REFERENCES flights (flight_id) ON DELETE CASCADE,"
            + " FOREIGN KEY (passenger_id) REFERENCES passengers (passenger_id) ON DELETE CASCADE)";

    private SchemaManager() {
    }

    public static void createTables(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            // DatabaseMetaData: tables without these columns are from an older version
            if (tableExists(connection, "passengers") && (!columnExists(connection, "passengers", "total_spent")
                    || !columnExists(connection, "tickets", "traveller"))) {
                System.out.println("Old SkyNet tables found. They are replaced with the new ones.");
                statement.executeUpdate("DROP TABLE IF EXISTS blocked_seats");
                statement.executeUpdate("DROP TABLE IF EXISTS seat_holds");
                statement.executeUpdate("DROP TABLE IF EXISTS tickets");
                statement.executeUpdate("DROP TABLE IF EXISTS passengers");
                statement.executeUpdate("DROP TABLE IF EXISTS flights");
            }
            statement.executeUpdate(CREATE_FLIGHTS);
            statement.executeUpdate(CREATE_PASSENGERS);
            statement.executeUpdate(CREATE_TICKETS);
            statement.executeUpdate(CREATE_SEAT_HOLDS);
        }
    }

    private static boolean tableExists(Connection connection, String table) throws SQLException {
        DatabaseMetaData meta = connection.getMetaData();
        try (ResultSet rs = meta.getTables(connection.getCatalog(), null, table, null)) {
            return rs.next();
        }
    }

    private static boolean columnExists(Connection connection, String table, String column) throws SQLException {
        DatabaseMetaData meta = connection.getMetaData();
        try (ResultSet rs = meta.getColumns(connection.getCatalog(), null, table, column)) {
            return rs.next();
        }
    }

    public static boolean isEmpty(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM flights")) {
            rs.next();
            return rs.getInt(1) == 0;
        }
    }

    public static void clearTables(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM seat_holds");
            statement.executeUpdate("DELETE FROM tickets");
            statement.executeUpdate("DELETE FROM passengers");
            statement.executeUpdate("DELETE FROM flights");
        }
    }
}
