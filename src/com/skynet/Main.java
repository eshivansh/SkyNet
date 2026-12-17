package com.skynet;

import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.Role;
import com.skynet.exception.DatabaseException;
import com.skynet.model.Passenger;
import com.skynet.repository.JdbcAirlineStore;
import com.skynet.security.Session;
import com.skynet.service.BookingAndGateService;
import com.skynet.ui.AirlineActions;
import com.skynet.ui.DatabaseOptions;
import com.skynet.ui.RoleMenu;

import static com.skynet.ui.ConsoleInput.readInt;
import static com.skynet.ui.ConsoleInput.readText;

/**
 * Entry point. Loads the data (from MySQL when it is running), then shows the start screen
 * where the user picks Passenger, Booking counter or Admin.
 */
public class Main {
    // one store, one service and one set of database screens, shared by every role
    private static final JdbcAirlineStore store = new JdbcAirlineStore();
    private static final BookingAndGateService service = new BookingAndGateService(store);
    private static final DatabaseOptions database = new DatabaseOptions(service, store);

    public static void main(String[] args) {
        loadData();
        boolean running = true;
        while (running) {
            printStartMenu();
            int choice = readInt("Enter choice: ");
            // an error inside a menu is printed and the user is back at the start screen; the app keeps running
            try {
                switch (choice) {
                    case 1: openPassenger(); break;
                    case 2: open(new Session(Role.COUNTER_STAFF, null)); break;
                    case 3: open(new Session(Role.ADMIN, null)); break;
                    case 0: running = false; break;
                    default: System.out.println("  Please choose a number from the menu.");
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println("  ERROR: " + e.getMessage());
            }
        }
        System.out.println("Thank you for flying SkyNet. Goodbye!");
    }

    private static void printStartMenu() {
        System.out.println("\n==========================================");
        System.out.println("      SKYNET AIRLINES - RESERVATIONS");
        System.out.println("==========================================");
        System.out.println(" 1. Passenger");
        System.out.println(" 2. Booking counter");
        System.out.println(" 3. Admin");
        System.out.println(" 0. Exit");
    }

    /** Passenger mode: asks which passenger is using the app, then opens that passenger's own menu. */
    private static void openPassenger() {
        service.refresh();
        String id = readText("Passenger ID (e.g. P101): ");
        Passenger passenger = service.lookupPassenger(id).orElseThrow(() -> new IllegalArgumentException(
                "Passenger " + id.trim().toUpperCase() + " not found."));
        System.out.println("  Welcome, " + passenger.getName() + " (" + passenger.getPassengerId() + ").");
        open(new Session(Role.PASSENGER, passenger.getPassengerId()));
    }

    /** AirlineActions holds every action; RoleMenu shows only the ones this role is allowed to use. */
    private static void open(Session session) {
        RoleMenu.open(session, new AirlineActions(session, service, database), service);
    }

    /**
     * Uses the data already in MySQL. On the first run the tables are empty, so the sample data
     * is saved into them. If MySQL cannot be reached, the app still runs with the sample data in memory.
     */
    private static void loadData() {
        try {
            if (database.loadExistingData()) {
                return;
            }
            loadSampleData();
            store.saveAll();
            System.out.println("Sample data saved in MySQL.");
        } catch (DatabaseException e) {
            System.out.println("  " + e.getMessage());
            System.out.println("  Working without MySQL: changes will not be saved. Start MySQL and restart the app to save them.");
            if (service.getAllFlights().isEmpty()) {
                loadSampleData();
            }
        }
    }

    /** 4 flights and 15 passengers to demo with. Passenger IDs are given in order: P101, P102, ... */
    private static void loadSampleData() {
        service.addFlight("SN101", "Delhi", "Mumbai", 5, 4500);
        service.addFlight("SN202", "Mumbai", "Bengaluru", 8, 3800);
        service.addFlight("SN303", "Bengaluru", "Kolkata", 6, 5200);
        service.addFlight("SN404", "Chennai", "Delhi", 10, 6000);

        service.registerPassenger("Aarav Sharma", LoyaltyTier.SILVER, 20000);
        service.registerPassenger("Priya Verma", LoyaltyTier.VIP, 50000);
        service.registerPassenger("Rohan Mehta", LoyaltyTier.GOLD, 15000);
        service.registerPassenger("Ananya Iyer", LoyaltyTier.PLATINUM, 60000);
        service.registerPassenger("Vikram Singh", LoyaltyTier.SILVER, 25000);
        service.registerPassenger("Sneha Kapoor", LoyaltyTier.GOLD, 40000);
        service.registerPassenger("Arjun Nair", LoyaltyTier.VIP, 18000);
        service.registerPassenger("Kavya Reddy", LoyaltyTier.PLATINUM, 12000);
        service.registerPassenger("Rahul Gupta", LoyaltyTier.SILVER, 2000);
        service.registerPassenger("Meera Joshi", LoyaltyTier.GOLD, 30000);
        service.registerPassenger("Karan Malhotra", LoyaltyTier.PLATINUM, 35000);
        service.registerPassenger("Isha Patel", LoyaltyTier.VIP, 80000);
        service.registerPassenger("Dev Bansal", LoyaltyTier.SILVER, 14000);
        service.registerPassenger("Neha Chawla", LoyaltyTier.GOLD, 9000);
        service.registerPassenger("Siddharth Rao", LoyaltyTier.SILVER, 7000);
        System.out.println("Sample data loaded: 4 flights, 15 passengers.");
    }
}
