package com.skynet.ui;

import com.skynet.db.BookingRecord;
import com.skynet.db.PassengerDao;
import com.skynet.db.TicketDao;
import com.skynet.exception.DatabaseException;
import com.skynet.model.Passenger;
import com.skynet.repository.JdbcAirlineStore;
import com.skynet.service.BookingAndGateService;
import com.skynet.util.Pair;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static com.skynet.ui.ConsoleInput.readOption;
import static com.skynet.ui.ConsoleInput.readText;

/** The screens that work with MySQL directly: loading at start-up, the bookings report and the name search. */
public class DatabaseOptions {
    private final BookingAndGateService service;
    private final JdbcAirlineStore store;

    public DatabaseOptions(BookingAndGateService service, JdbcAirlineStore store) {
        this.service = service;
        this.store = store;
    }

    /** Connects and loads the tables. Returns false if the tables are still empty. */
    public boolean loadExistingData() {
        store.connect();
        Map<String, Integer> rows = store.countRows();
        if (isEmpty(rows)) {
            return false;
        }
        useDatabaseData();
        System.out.println("Loaded from MySQL: " + describe(rows) + ".");
        return true;
    }

    /** Switches the store to MySQL and loads everything from it. */
    private void useDatabaseData() {
        store.setLive(true);
        try {
            service.refresh();
        } catch (DatabaseException e) {
            store.setLive(false);
            throw e;
        }
    }

    /** passengerId null means all passengers. Totals cover every booking, so only staff see them. */
    public void viewBookings(String passengerId, boolean showTotals) {
        String[] filters = {null, "CONFIRMED", "STANDBY", "CANCELLED"};
        String status = filters[readOption("Show", filters.length, "1=ALL 2=CONFIRMED 3=STANDBY 4=CANCELLED")];
        List<BookingRecord> records = service.findBookings(status, passengerId);
        if (records.isEmpty()) {
            System.out.println("  No bookings found.");
            return;
        }
        System.out.println("\n  Ticket    Passenger          Tier      Flight  Route                    Seat  Class     Fare           Status     Booked");
        for (BookingRecord r : records) {
            System.out.printf("  %-9s %-18s %-9s %-7s %-24s %-5s %-9s Rs.%,-11.2f %-10s %s%n", r.getTicketId(),
                    r.getPassengerName(), r.getTier(), r.getFlightId(), r.getRoute(),
                    r.getSeat() == null ? "-" : r.getSeat(), r.getFareClass(), r.getFare(),
                    r.getStatus(), r.getBookedAt());
        }
        if (showTotals && store.isLive()) {
            printTotals();
        }
    }

    /** Totals from the GROUP BY query, shown to staff only. */
    private void printTotals() {
        try (Connection connection = store.openConnection()) {
            System.out.println("\n  Totals for all bookings:");
            for (Map.Entry<String, Pair<Integer, Double>> e : new TicketDao(connection).summaryByStatus().entrySet()) {
                System.out.printf("   %-10s %3d tickets  Rs.%,.2f%n", e.getKey(), e.getValue().getFirst(),
                        e.getValue().getSecond());
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    /** Runs the same name search twice, safe and unsafe, to show why PreparedStatement matters. */
    public void searchByName() {
        if (!store.isLive()) {
            System.out.println("  This option needs MySQL. Start MySQL and restart the app.");
            return;
        }
        System.out.println("  Try a real name (e.g. Priya Verma), then try:  x' OR '1'='1");
        String name = readText("Name to search: ");
        try (Connection connection = store.openConnection()) {
            PassengerDao dao = new PassengerDao(connection);

            System.out.println("\n  1) Safe search:");
            List<Passenger> safe = dao.findByName(name);
            printMatches(safe);

            System.out.println("\n  2) Unsafe search:");
            List<Passenger> unsafe = dao.findByNameUnsafe(name);
            printMatches(unsafe);

            if (unsafe.size() != safe.size()) {
                System.out.println("\n  The input changed the meaning of the second query and leaked " + unsafe.size()
                        + " rows. The safe search treated it as plain text.");
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    private static void printMatches(List<Passenger> passengers) {
        System.out.println("   Rows returned: " + passengers.size());
        for (Passenger p : passengers) {
            System.out.printf("     %-6s %-19s %-9s Rs.%,.2f%n", p.getPassengerId(), p.getName(), p.getTier(),
                    p.getWalletBalance());
        }
    }

    private static boolean isEmpty(Map<String, Integer> rows) {
        return rows.values().stream().allMatch(count -> count == 0);
    }

    private static String describe(Map<String, Integer> rows) {
        return rows.get("flights") + " flights, " + rows.get("passengers") + " passengers, " + rows.get("tickets")
                + " tickets";
    }
}
