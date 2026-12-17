package com.skynet.ui;

import com.skynet.enums.Permission;
import com.skynet.security.Session;
import com.skynet.service.BookingAndGateService;

import java.util.ArrayList;
import java.util.List;

import static com.skynet.enums.Permission.ALL_TICKETS;
import static com.skynet.enums.Permission.GATE_OPERATIONS;
import static com.skynet.enums.Permission.MANAGE_FLIGHTS;
import static com.skynet.enums.Permission.MANAGE_PASSENGERS;
import static com.skynet.enums.Permission.OWN_ACCOUNT;
import static com.skynet.enums.Permission.OWN_TICKETS;
import static com.skynet.enums.Permission.PASSENGER_DESK;
import static com.skynet.enums.Permission.REPORTS;
import static com.skynet.enums.Permission.SYSTEM_TOOLS;
import static com.skynet.enums.Permission.TOP_UP_ANY_WALLET;
import static com.skynet.enums.Permission.VIEW_ALL_BOOKINGS;
import static com.skynet.enums.Permission.VIEW_FLIGHTS;
import static com.skynet.ui.ConsoleInput.readInt;

/** Shows the menu of the chosen role. Each item needs one permission, which is checked before it runs. */
public final class RoleMenu {

    /** Like Runnable, but may throw InterruptedException (the thread demos do). */
    @FunctionalInterface
    interface Action {
        void run() throws InterruptedException;
    }

    /** One menu line: its text, the permission it needs and the method it runs. */
    private static final class Item {
        final String label;
        final Permission permission;
        final Action action;
        // true: load the latest data from MySQL before running
        final boolean usesData;

        Item(String label, Permission permission, Action action, boolean usesData) {
            this.label = label;
            this.permission = permission;
            this.action = action;
            this.usesData = usesData;
        }
    }

    private RoleMenu() {
    }

    /** Shows the menu until the user picks 0. Errors are printed and the menu is shown again. */
    public static void open(Session session, AirlineActions actions, BookingAndGateService service) {
        List<Item> items = itemsFor(session, actions);
        while (true) {
            printMenu(session, items);
            int choice = readInt("Enter choice: ");
            if (choice == 0) {
                return;
            }
            if (choice < 1 || choice > items.size()) {
                System.out.println("  Please choose a number from the menu.");
                continue;
            }
            Item item = items.get(choice - 1);
            try {
                // the permission is checked every time an item runs
                session.require(item.permission);
                if (item.usesData) {
                    service.refresh();
                }
                item.action.run();
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println("  ERROR: " + e.getMessage());
            } catch (InterruptedException e) {
                System.out.println("  Interrupted: " + e.getMessage());
            }
        }
    }

    /** The items of each role, in menu order. a::bookTicket is a method reference to the action. */
    private static List<Item> itemsFor(Session session, AirlineActions a) {
        List<Item> items = new ArrayList<>();
        switch (session.getRole()) {
            case PASSENGER:
                add(items, "View flights", VIEW_FLIGHTS, a::viewFlights);
                add(items, "Book a ticket", OWN_TICKETS, a::bookTicket);
                add(items, "My bookings", OWN_TICKETS, a::viewBookings);
                add(items, "Cancel my ticket", OWN_TICKETS, a::cancelTicket);
                add(items, "Print my boarding pass", OWN_TICKETS, a::printBoardingPass);
                add(items, "My account", OWN_ACCOUNT, a::myAccount);
                add(items, "Add money to my wallet", OWN_ACCOUNT, a::topUpWallet);
                break;
            case COUNTER_STAFF:
                add(items, "View flights", VIEW_FLIGHTS, a::viewFlights);
                add(items, "Register passenger", PASSENGER_DESK, a::registerPassenger);
                add(items, "Find passenger by ID", PASSENGER_DESK, a::findPassenger);
                add(items, "View passenger accounts", PASSENGER_DESK, a::viewPassengers);
                add(items, "Book ticket", ALL_TICKETS, a::bookTicket);
                add(items, "Cancel ticket", ALL_TICKETS, a::cancelTicket);
                add(items, "View bookings", VIEW_ALL_BOOKINGS, a::viewBookings);
                add(items, "Find ticket's flight", ALL_TICKETS, a::findTicketFlight);
                add(items, "View standby list", GATE_OPERATIONS, a::viewStandbyList);
                add(items, "Gate boarding order", GATE_OPERATIONS, a::viewBoardingOrder);
                add(items, "Print boarding pass", ALL_TICKETS, a::printBoardingPass);
                add(items, "Add money to a wallet", TOP_UP_ANY_WALLET, a::topUpWallet);
                break;
            case ADMIN:
                add(items, "View flights", VIEW_FLIGHTS, a::viewFlights);
                add(items, "Add flight", MANAGE_FLIGHTS, a::addFlight);
                add(items, "Block or unblock a seat", MANAGE_FLIGHTS, a::blockSeat);
                add(items, "Register passenger", PASSENGER_DESK, a::registerPassenger);
                add(items, "View passenger accounts", PASSENGER_DESK, a::viewPassengers);
                add(items, "Find passenger by ID", PASSENGER_DESK, a::findPassenger);
                add(items, "Update passenger wallet", MANAGE_PASSENGERS, a::updateWallet);
                add(items, "Add money to a wallet", TOP_UP_ANY_WALLET, a::topUpWallet);
                add(items, "Delete passenger", MANAGE_PASSENGERS, a::deletePassenger);
                add(items, "Search passenger by name", MANAGE_PASSENGERS, a::searchByName);
                add(items, "Book ticket", ALL_TICKETS, a::bookTicket);
                add(items, "Cancel ticket", ALL_TICKETS, a::cancelTicket);
                add(items, "View bookings", VIEW_ALL_BOOKINGS, a::viewBookings);
                add(items, "Find ticket's flight", ALL_TICKETS, a::findTicketFlight);
                add(items, "View standby list", GATE_OPERATIONS, a::viewStandbyList);
                add(items, "Gate boarding order", GATE_OPERATIONS, a::viewBoardingOrder);
                add(items, "Print boarding pass", ALL_TICKETS, a::printBoardingPass);
                add(items, "Last activity", REPORTS, a::viewActivity);
                add(items, "Reports menu", REPORTS, a::openReports);
                add(items, "Booking counters", SYSTEM_TOOLS, a::runBookingCounters);
                add(items, "Flight monitor", SYSTEM_TOOLS, a::toggleMonitor);
                items.add(new Item("Thread lifecycle demo", SYSTEM_TOOLS, a::runThreadDemo, false));
                break;
            default:
                break;
        }
        return items;
    }

    private static void add(List<Item> items, String label, Permission permission, Action action) {
        items.add(new Item(label, permission, action, true));
    }

    /** Prints the items in two columns: the first half on the left, the second half on the right. */
    private static void printMenu(Session session, List<Item> items) {
        System.out.println("\n==========================================");
        System.out.println("  SKYNET AIRLINES - " + session.getRole().getLabel().toUpperCase());
        System.out.println("==========================================");
        int rows = (items.size() + 1) / 2;
        for (int row = 0; row < rows; row++) {
            String left = (row + 1) + ". " + items.get(row).label;
            int right = row + rows;
            if (right < items.size()) {
                System.out.printf(" %-32s %s%n", left, (right + 1) + ". " + items.get(right).label);
            } else {
                System.out.println(" " + left);
            }
        }
        System.out.println(" 0. Back to start");
    }
}
