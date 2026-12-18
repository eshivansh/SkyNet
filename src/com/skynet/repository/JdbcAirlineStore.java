package com.skynet.repository;

import com.skynet.db.BookingRecord;
import com.skynet.db.DatabaseConnection;
import com.skynet.db.FlightDao;
import com.skynet.db.PassengerDao;
import com.skynet.db.SchemaManager;
import com.skynet.db.TicketDao;
import com.skynet.enums.TicketStatus;
import com.skynet.exception.DatabaseException;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.SeatHold;
import com.skynet.model.Ticket;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

// write-through: each change goes to MySQL first, then into memory
public class JdbcAirlineStore extends InMemoryAirlineStore {

    private interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    private DatabaseConnection database;
    private boolean live = false;

    // typedPassword is null to use the password in db.properties
    public void connect(String typedPassword) {
        try {
            database = new DatabaseConnection(typedPassword);
        } catch (FileNotFoundException e) {
            throw new DatabaseException(DatabaseConnection.CONFIG_FILE + " not found. Run the app from the SkyNet folder.");
        } catch (IOException e) {
            throw new DatabaseException("Could not read " + DatabaseConnection.CONFIG_FILE + ": " + e.getMessage());
        } catch (ClassNotFoundException e) {
            throw new DatabaseException("MySQL driver not found. Start the app with run.bat or run.sh.");
        }
        inTransaction(connection -> {
            SchemaManager.createTables(connection);
            return null;
        });
    }

    public boolean isLive() {
        return live;
    }

    public boolean isDatabaseEmpty() {
        return inTransaction(SchemaManager::isEmpty);
    }

    public void goLive() {
        live = true;
        reload();
    }

    @Override
    public void reload() {
        if (!live) {
            return;
        }
        inTransaction(connection -> {
            List<Flight> flights = new FlightDao(connection).findAll();
            List<Passenger> passengers = new PassengerDao(connection).findAll();
            List<Ticket> tickets = new TicketDao(connection).findAll(passengers, flights);
            replaceAll(flights, passengers, tickets);
            return null;
        });
    }

    public void saveAll() {
        inTransaction(connection -> {
            SchemaManager.clearTables(connection);
            FlightDao flightDao = new FlightDao(connection);
            for (Flight f : getAllFlights()) {
                flightDao.insert(f);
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

    // read from MySQL each time, so holds made by another running copy of the app are seen
    @Override
    public List<SeatHold> getHolds(String flightId) {
        if (!live) {
            return super.getHolds(flightId);
        }
        return inTransaction(connection -> new FlightDao(connection).findHolds(flightId));
    }

    @Override
    public void saveHold(SeatHold hold) {
        if (live) {
            // checked inside the same transaction, so another copy of the app cannot have taken the seat meanwhile
            inTransaction(connection -> {
                FlightDao dao = new FlightDao(connection);
                for (SeatHold other : dao.findHolds(hold.getFlightId())) {
                    if (other.getSeat().equals(hold.getSeat()) && !other.isFor(hold.getPassengerId())) {
                        throw new IllegalStateException("Seat " + hold.getSeat() + " was just held by someone else.");
                    }
                }
                return dao.saveHold(hold);
            });
        }
        super.saveHold(hold);
    }

    @Override
    public void removeHold(String flightId, String seat) {
        if (live) {
            inTransaction(connection -> new FlightDao(connection).deleteHold(flightId, seat));
        }
        super.removeHold(flightId, seat);
    }

    @Override
    public void addFlight(Flight flight) {
        if (live) {
            inTransaction(connection -> new FlightDao(connection).insert(flight));
        }
        super.addFlight(flight);
    }

    @Override
    public void updateFlight(Flight flight) {
        if (live) {
            inTransaction(connection -> new FlightDao(connection).update(flight));
        }
        super.updateFlight(flight);
    }

    @Override
    public void addPassenger(Passenger passenger) {
        if (live) {
            inTransaction(connection -> new PassengerDao(connection).insert(passenger));
        }
        super.addPassenger(passenger);
    }

    @Override
    public void updatePassenger(Passenger passenger) {
        if (live) {
            inTransaction(connection -> new PassengerDao(connection).update(passenger));
        }
        super.updatePassenger(passenger);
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
                saveFlightAndWallet(connection, ticket);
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
                    saveFlightAndWallet(connection, t);
                    ticketDao.update(t);
                }
                return null;
            });
        }
        super.updateTickets(tickets);
    }

    @Override
    public List<BookingRecord> findBookings(TicketStatus status) {
        if (!live) {
            return super.findBookings(status);
        }
        return inTransaction(connection -> new TicketDao(connection).findBookings(status));
    }

    public List<String> bookingSummary() {
        return inTransaction(connection -> new TicketDao(connection).summaryByStatus());
    }

    private static void saveFlightAndWallet(Connection connection, Ticket ticket) throws SQLException {
        new FlightDao(connection).update(ticket.getFlight());
        new PassengerDao(connection).update(ticket.getPassenger());
    }

    // commit if all statements succeed, otherwise roll back
    private <T> T inTransaction(SqlWork<T> work) {
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }
}
