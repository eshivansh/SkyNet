package com.skynet.repository;

import com.skynet.db.BookingRecord;
import com.skynet.db.DatabaseConnection;
import com.skynet.db.FlightDao;
import com.skynet.db.PassengerDao;
import com.skynet.db.SchemaManager;
import com.skynet.db.TicketDao;
import com.skynet.exception.DatabaseException;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps the in-memory collections and the MySQL tables the same. Every change is written to MySQL
 * first, in a transaction, and reload() reads the tables back into memory.
 * Until setLive(true) or saveAll() is called it works in memory only.
 */
public class JdbcAirlineStore extends InMemoryAirlineStore {

    /** A piece of database work that may throw SQLException; inTransaction() runs it. */
    @FunctionalInterface
    private interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    private DatabaseConnection database = null;
    // false until the data is loaded from or saved to MySQL; until then nothing is written to MySQL
    private boolean live = false;

    /** Reads db.properties, connects and creates any missing tables. Throws DatabaseException if MySQL is down. */
    public void connect() {
        DatabaseConnection candidate = database == null ? readConfig() : database;
        try (Connection connection = candidate.getConnection()) {
            SchemaManager.createTables(connection);
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
        database = candidate;
    }

    /** Turns each start-up problem into a clear message. */
    private static DatabaseConnection readConfig() {
        try {
            return new DatabaseConnection();
        } catch (FileNotFoundException e) {
            throw new DatabaseException(DatabaseConnection.CONFIG_FILE + " not found. Copy db.properties.example to "
                    + DatabaseConnection.CONFIG_FILE + " and put your MySQL user and password in it.");
        } catch (IOException e) {
            throw new DatabaseException("Could not read " + DatabaseConnection.CONFIG_FILE + ": " + e.getMessage());
        } catch (ClassNotFoundException e) {
            throw new DatabaseException("MySQL JDBC driver (" + DatabaseConnection.DRIVER_CLASS + ") is not on the"
                    + " classpath. Start the app with run.bat / run.sh, or add lib/mysql-connector-j-*.jar to -cp.");
        }
    }

    public boolean isLive() {
        return live;
    }

    public void setLive(boolean live) {
        this.live = live;
    }

    /** For the screens that run their own queries (booking totals, name search). */
    public Connection openConnection() {
        try {
            return database.getConnection();
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    /** Rows in each table; empty tables mean this is the first run. */
    public Map<String, Integer> countRows() {
        return inTransaction(connection -> {
            Map<String, Integer> counts = new HashMap<>();
            for (String table : SchemaManager.TABLES) {
                counts.put(table, SchemaManager.countRows(connection, table));
            }
            return counts;
        });
    }

    /** Loads every table into memory, so changes made by another copy of the app are seen too. */
    @Override
    public void reload() {
        if (!live) {
            return;
        }
        inTransaction(connection -> {
            FlightDao flightDao = new FlightDao(connection);
            List<Flight> flights = flightDao.findAll();
            Map<String, List<String>> blocked = flightDao.findBlockedSeats();
            for (Flight f : flights) {
                blocked.getOrDefault(f.getFlightId(), List.of()).forEach(f::blockSeat);
            }
            List<Passenger> passengers = new PassengerDao(connection).findAll();
            List<Ticket> tickets = new TicketDao(connection).findAll(passengers, flights);
            replaceAll(flights, passengers, tickets);
            return null;
        });
    }

    /** Replaces everything in the tables with the data in memory, in one transaction. */
    public void saveAll() {
        inTransaction(connection -> {
            SchemaManager.clearTables(connection);
            FlightDao flightDao = new FlightDao(connection);
            for (Flight f : getAllFlights()) {
                flightDao.insert(f);
                for (String seat : f.getBlockedSeats()) {
                    flightDao.insertBlockedSeat(f.getFlightId(), seat);
                }
            }
            PassengerDao passengerDao = new PassengerDao(connection);
            for (Passenger p : getAllPassengers()) {
                passengerDao.insert(p);
            }
            TicketDao ticketDao = new TicketDao(connection);
            for (Ticket t : getAllTickets()) {
                ticketDao.insert(t);
            }
            return null;
        });
        live = true;
    }

    // ---- Write-through: each change goes to MySQL first. Memory is changed only if that worked. ----
    @Override
    public void addFlight(Flight flight) {
        if (live) {
            inTransaction(connection -> new FlightDao(connection).insert(flight));
        }
        super.addFlight(flight);
    }

    @Override
    public void addPassenger(Passenger passenger) {
        if (live) {
            inTransaction(connection -> new PassengerDao(connection).insert(passenger));
        }
        super.addPassenger(passenger);
    }

    @Override
    public Optional<Passenger> lookupPassenger(String passengerId) {
        if (!live) {
            return super.lookupPassenger(passengerId);
        }
        return inTransaction(connection -> new PassengerDao(connection).findById(passengerId));
    }

    @Override
    public void updateWallet(Passenger passenger, double newBalance) {
        if (live) {
            inTransaction(connection -> new PassengerDao(connection)
                    .updateWallet(passenger.getPassengerId(), newBalance));
        }
        super.updateWallet(passenger, newBalance);
    }

    @Override
    public void removePassenger(String passengerId) {
        if (live) {
            inTransaction(connection -> new PassengerDao(connection).delete(passengerId));
        }
        super.removePassenger(passengerId);
    }

    @Override
    public void addTicket(Ticket ticket) {
        if (live) {
            inTransaction(connection -> {
                // the free seats, the wallet and the ticket are saved together: all or nothing
                saveSeatsAndWallet(connection, ticket);
                return new TicketDao(connection).insert(ticket);
            });
        }
        super.addTicket(ticket);
    }

    @Override
    public void updateTickets(List<Ticket> tickets) {
        if (live) {
            inTransaction(connection -> {
                TicketDao ticketDao = new TicketDao(connection);
                for (Ticket t : tickets) {
                    saveSeatsAndWallet(connection, t);
                    ticketDao.update(t);
                }
                return null;
            });
        }
        super.updateTickets(tickets);
    }

    @Override
    public void blockSeat(Flight flight, String seat) {
        if (live) {
            inTransaction(connection -> {
                FlightDao dao = new FlightDao(connection);
                dao.update(flight);
                return dao.insertBlockedSeat(flight.getFlightId(), seat);
            });
        }
    }

    @Override
    public void unblockSeat(Flight flight, String seat, Ticket promoted) {
        if (live) {
            inTransaction(connection -> {
                FlightDao dao = new FlightDao(connection);
                dao.update(flight);
                dao.deleteBlockedSeat(flight.getFlightId(), seat);
                if (promoted != null) {
                    new PassengerDao(connection).update(promoted.getPassenger());
                    new TicketDao(connection).update(promoted);
                }
                return null;
            });
        }
    }

    @Override
    public List<BookingRecord> findBookings(String status, String passengerId) {
        if (!live) {
            return super.findBookings(status, passengerId);
        }
        return inTransaction(connection -> new TicketDao(connection).findBookings(status, passengerId));
    }

    /** A booking changes the flight's free seats and the passenger's wallet, so both are saved. */
    private static void saveSeatsAndWallet(Connection connection, Ticket ticket) throws SQLException {
        new FlightDao(connection).update(ticket.getFlight());
        new PassengerDao(connection).update(ticket.getPassenger());
    }

    /**
     * Runs the work as one transaction: commit if everything worked, roll back if anything failed.
     * SQL errors become DatabaseException, so callers need no try/catch for SQLException.
     */
    private <T> T inTransaction(SqlWork<T> work) {
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                rollback(connection, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        } catch (IllegalArgumentException e) {
            throw new DatabaseException("A row in MySQL is not valid: " + e.getMessage());
        }
    }

    /** If the rollback fails too, that error is attached to the original one. */
    private static void rollback(Connection connection, Exception reason) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            reason.addSuppressed(e);
        }
    }
}
