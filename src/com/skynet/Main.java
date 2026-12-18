package com.skynet;

import com.skynet.exception.DatabaseException;
import com.skynet.model.Passenger;
import com.skynet.repository.JdbcAirlineStore;
import com.skynet.service.BookingAndGateService;
import com.skynet.service.SampleData;
import com.skynet.ui.ConsoleInput;
import com.skynet.ui.PassengerMenu;
import com.skynet.ui.StaffMenu;

import java.util.Arrays;
import java.util.TimeZone;

import static com.skynet.ui.ConsoleInput.pick;

public class Main {
    private static final JdbcAirlineStore store = new JdbcAirlineStore();
    private static final BookingAndGateService service = new BookingAndGateService(store);

    public static void main(String[] args) {
        // all times are Indian Standard Time, whatever the computer's own time zone is
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
        loadData();
        ConsoleInput.pause();
        while (true) {
            ConsoleInput.header("SKYNET AIRLINES - RESERVATIONS" + (store.isLive() ? "   (MySQL)" : "   (no database)"));
            int choice = ConsoleInput.menu("Who is using the system?", "Exit", Arrays.asList("Passenger",
                    "New passenger (register)", "Booking counter", "Admin"));
            try {
                switch (choice) {
                    case 1: openPassenger(); break;
                    case 2: new PassengerMenu(service, StaffMenu.registerPassenger(service)).open(); break;
                    case 3: new StaffMenu(service, store, false).open(); break;
                    case 4: new StaffMenu(service, store, true).open(); break;
                    default:
                        System.out.println("  Thank you for flying SkyNet. Goodbye!");
                        return;
                }
            } catch (DatabaseException e) {
                PassengerMenu.handleDatabaseError(service, e);
                ConsoleInput.pause();
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(ConsoleInput.red("  ERROR: " + e.getMessage()));
                ConsoleInput.pause();
            }
        }
    }

    private static void openPassenger() {
        Passenger me = pick("Who are you?", String.format("%-5s %s", "ID", "Name"), service.getAllPassengers(),
                p -> String.format("%-5s %s", p.getPassengerId(), p.getName()));
        if (me != null) {
            new PassengerMenu(service, me).open();
        }
    }

    // tries db.properties first and asks for the password only if MySQL refuses it
    private static void connect() {
        try {
            store.connect(null);
        } catch (DatabaseException e) {
            DatabaseException refused = e;
            while (refused.isLoginRefused() && ConsoleInput.arrowKeys()) {
                System.out.println("  MySQL refused the password.");
                String password = ConsoleInput.readPassword("  MySQL password (Enter to run without saving): ");
                if (password.isEmpty()) {
                    throw refused;
                }
                try {
                    store.connect(password);
                    return;
                } catch (DatabaseException again) {
                    refused = again;
                }
            }
            throw refused;
        }
    }

    // MySQL first; on the first run the sample data is saved there; without MySQL it runs in memory
    private static void loadData() {
        try {
            connect();
            if (store.isDatabaseEmpty()) {
                SampleData.load(service);
                store.saveAll();
                System.out.println("  Sample data saved in MySQL.");
            } else {
                store.goLive();
                service.refresh();
                System.out.println("  Loaded " + service.getAllFlights().size() + " flights and "
                        + service.getAllPassengers().size() + " passengers from MySQL.");
            }
        } catch (DatabaseException e) {
            System.out.println("  " + e.getMessage());
            System.out.println("  Running without MySQL: nothing will be saved."
                    + " Check that MySQL is running and the password in db.properties is right.");
            if (service.getAllFlights().isEmpty()) {
                SampleData.load(service);
            }
        } catch (IllegalArgumentException e) {
            // a row in MySQL breaks today's rules; better to stop than to run on half the data
            System.out.println("  Data in MySQL could not be read: " + e.getMessage());
            System.out.println("  Fix that row, or run DROP DATABASE skynet; to start again with sample data.");
            System.exit(1);
        }
    }
}
