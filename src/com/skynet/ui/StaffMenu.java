package com.skynet.ui;

import com.skynet.concurrency.FlightMonitoringDaemon;
import com.skynet.concurrency.BulkBookingProcessor;
import com.skynet.db.BookingRecord;
import com.skynet.enums.TicketStatus;
import com.skynet.exception.DatabaseException;
import com.skynet.io.TicketFiles;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;
import com.skynet.repository.JdbcAirlineStore;
import com.skynet.service.BookingAndGateService;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.stream.Collectors;

import static com.skynet.ui.ConsoleInput.confirm;
import static com.skynet.ui.ConsoleInput.green;
import static com.skynet.ui.ConsoleInput.menu;
import static com.skynet.ui.ConsoleInput.pick;
import static com.skynet.ui.ConsoleInput.readDouble;
import static com.skynet.ui.ConsoleInput.readInt;
import static com.skynet.ui.ConsoleInput.readText;
import static com.skynet.ui.ConsoleInput.red;
import static com.skynet.ui.ConsoleInput.showPaged;
import static com.skynet.ui.PassengerMenu.FLIGHT_HEADER;
import static com.skynet.ui.PassengerMenu.WHEN;
import static com.skynet.ui.PassengerMenu.flightLine;

// booking counter sees the first 5 options; the admin also manages flights, reports and group files
public class StaffMenu {
    private static final int COUNTER_OPTIONS = 5;
    private static final DateTimeFormatter INPUT_TIME = DateTimeFormatter.ofPattern("dd-MM-uuuu HH:mm")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final List<String> OPTIONS = Arrays.asList("Departures board (live)", "Book for a passenger",
            "Cancel a ticket", "Bookings", "Passengers", "Flights", "Reports", "Bulk booking from a file",
            "Recent activity");
    private static final String PASSENGER_HEADER = String.format("%-5s %-18s %-9s %15s %15s",
            "ID", "Name", "Tier", "Spent", "Wallet");

    private final BookingAndGateService service;
    private final JdbcAirlineStore store;
    private final boolean admin;

    public StaffMenu(BookingAndGateService service, JdbcAirlineStore store, boolean admin) {
        this.service = service;
        this.store = store;
        this.admin = admin;
    }

    public void open() {
        List<String> options = admin ? OPTIONS : OPTIONS.subList(0, COUNTER_OPTIONS);
        while (true) {
            ConsoleInput.header(admin ? "ADMIN" : "BOOKING COUNTER");
            int choice = menu("Choose a task", "Back to start", options);
            if (choice == 0) {
                return;
            }
            try {
                run(choice);
            } catch (DatabaseException e) {
                PassengerMenu.handleDatabaseError(service, e);
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(red("  ERROR: " + e.getMessage()));
            } catch (InterruptedException e) {
                System.out.println("  Interrupted.");
            }
            ConsoleInput.pause();
        }
    }

    private void run(int choice) throws InterruptedException {
        switch (choice) {
            case 1: liveBoard(); break;
            case 2: bookFor(); break;
            case 3: PassengerMenu.cancel(service, service.getActiveTickets(null)); break;
            case 4: bookings(); break;
            case 5: passengers(); break;
            case 6: flights(); break;
            case 7: ReportMenu.open(service); break;
            case 8: bulkBooking(); break;
            default: showPaged("Recent activity", null, new ArrayList<>(service.getRecentActivity()), s -> "- " + s);
        }
    }

    private void bookings() {
        List<String> options = new ArrayList<>(Arrays.asList("All bookings", "Group bookings (who booked for whom)",
                "Standby list of a flight",
                "Gate boarding order", "Print a boarding pass"));
        if (admin) {
            options.add("Export bookings to CSV");
        }
        switch (menu("Bookings", "Back", options)) {
            case 1: allBookings(); break;
            case 2: groupBookings(); break;
            case 3: standbyList(); break;
            case 4: boardingOrder(); break;
            case 5: PassengerMenu.boardingPass(service.getActiveTickets(TicketStatus.CONFIRMED)); break;
            case 6: exportCsv(); break;
            default: break;
        }
    }

    private void passengers() {
        List<String> options = new ArrayList<>(Arrays.asList("Register a passenger", "Passengers and wallets",
                "Newest 5 passengers", "Add money to a wallet"));
        if (admin) {
            options.add("Delete a passenger");
        }
        switch (menu("Passengers", "Back", options)) {
            case 1: System.out.println(green("  Registered " + registerPassenger(service) + ".")); break;
            case 2: showPaged("Passengers", PASSENGER_HEADER, service.getAllPassengers(), StaffMenu::passengerLine); break;
            case 3: showPaged("Newest 5 passengers", PASSENGER_HEADER, service.getRecentPassengers(5),
                    StaffMenu::passengerLine); break;
            case 4: topUp(); break;
            case 5: deletePassenger(); break;
            default: break;
        }
    }

    private void flights() {
        switch (menu("Flights", "Back", Arrays.asList("Add a flight", "Delay or reschedule a flight",
                "Cancel a flight", "All flights"))) {
            case 1: addFlight(); break;
            case 2: rescheduleFlight(); break;
            case 3: cancelFlight(); break;
            case 4: showPaged("All flights", FLIGHT_HEADER, service.getAllFlights(), PassengerMenu::flightLine); break;
            default: break;
        }
    }

    private static String passengerLine(Passenger p) {
        return String.format("%-5s %-18s %-9s Rs.%,12.2f Rs.%,12.2f", p.getPassengerId(), p.getName(), p.getTier(),
                p.getTotalSpent(), p.getWalletBalance());
    }

    private Passenger pickPassenger(String title) {
        return pick(title, PASSENGER_HEADER, service.getAllPassengers(), StaffMenu::passengerLine);
    }

    private Flight pickFlight(String title, List<Flight> flights) {
        return pick(title, FLIGHT_HEADER, flights, PassengerMenu::flightLine);
    }

    private void bookFor() {
        Passenger passenger = pickPassenger("Book for which passenger?");
        if (passenger != null) {
            PassengerMenu.book(service, passenger, null);
        }
    }

    private void allBookings() {
        String choice = pick("Show which bookings?", null, Arrays.asList("All", "CONFIRMED", "STANDBY", "CANCELLED"),
                s -> s);
        if (choice == null) {
            return;
        }
        List<BookingRecord> records = service.findBookings(choice.equals("All") ? null : TicketStatus.valueOf(choice));
        showPaged(records.size() + " booking(s)", String.format("%-9s %-18s %-8s %-9s %-7s %-21s %-5s %-9s %-14s %-10s %s",
                "Ticket", "Traveller", "Booked by", "Tier", "Flight", "Route", "Seat", "Class", "Fare", "Status", "Booked (IST)"),
                records, r -> String.format("%-9s %-18s %-8s %-9s %-7s %-21s %-5s %-9s Rs.%,-11.2f %-10s %s",
                        r.getTicketId(), r.getPassengerName(), r.getBookedBy(), r.getTier(), r.getFlightId(), r.getRoute(),
                        r.getSeat() == null ? "-" : r.getSeat(), r.getFareClass(), r.getFare(), r.getStatus(),
                        r.getBookedAt().format(WHEN)));
        if (store.isLive()) {
            System.out.println("\n  Totals from MySQL (GROUP BY status):");
            store.bookingSummary().forEach(line -> System.out.println("   " + line));
        }
    }

    // active tickets grouped by who paid and which flight, drawn as a tree
    private void groupBookings() {
        Map<String, List<Ticket>> groups = service.getActiveTickets(null).stream()
                .collect(Collectors.groupingBy(t -> t.getPassenger().getPassengerId() + " " + t.getFlight().getFlightId(),
                        LinkedHashMap::new, Collectors.toList()));
        List<String> lines = new ArrayList<>();
        for (List<Ticket> group : groups.values()) {
            // a group is 2+ travellers, or one ticket bought for someone else
            if (group.size() < 2 && group.get(0).getTraveller().equalsIgnoreCase(group.get(0).getPassenger().getName())) {
                continue;
            }
            Ticket first = group.get(0);
            lines.add(String.format("%s %s (%s)  %s %s  %d travellers", first.getPassenger().getPassengerId(),
                    first.getPassenger().getName(), first.getPassenger().getTier(), first.getFlight().getFlightId(),
                    first.getFlight().getRoute(), group.size()));
            for (int i = 0; i < group.size(); i++) {
                Ticket t = group.get(i);
                lines.add(String.format("   %s %-9s %-18s %-5s %s", i == group.size() - 1 ? "`--" : "|--",
                        t.getTicketId(), t.getTraveller(), t.getSeat() == null ? "-" : t.getSeat(), t.getStatus()));
            }
        }
        showPaged("Group bookings: booked by -> travellers", null, lines, s -> s);
    }

    private void standbyList() {
        Flight flight = pickFlight("Standby list for which flight?", service.getAllFlights());
        if (flight != null) {
            showPaged("Standby on " + flight.getFlightId() + ", best first (tier, class, booking time)",
                    String.format("%-9s %-18s %-9s %-8s %s", "Ticket", "Traveller", "Tier", "Class", "Booked (IST)"),
                    service.getStandbyList(flight), t -> String.format("%-9s %-18s %-9s %-8s %s", t.getTicketId(),
                            t.getTraveller(), t.getPassenger().getTier(), t.getFareClass(), t.getBookedAt().format(WHEN)));
        }
    }

    private void boardingOrder() {
        Flight flight = pickFlight("Boarding order for which flight?", service.getAllFlights());
        if (flight == null) {
            return;
        }
        Queue<Ticket> queue = service.getBoardingQueue(flight);
        List<String> order = new ArrayList<>();
        while (!queue.isEmpty()) {
            Ticket t = queue.poll();
            order.add(String.format("%2d. %-18s %-9s %-8s %s", order.size() + 1, t.getTraveller(),
                    t.getPassenger().getTier(), t.getFareClass(), t.getSeat()));
        }
        showPaged("Boarding order for " + flight.getFlightId(), String.format("    %-18s %-9s %-8s %s",
                "Traveller", "Tier", "Class", "Seat"), order, s -> s);
    }

    // new passengers start at SILVER; the tier rises as they spend
    public static Passenger registerPassenger(BookingAndGateService service) {
        System.out.println("\n  New passenger " + service.nextPassengerId());
        String name = readText("  Full name: ").replaceAll("\\s+", " ");
        while (!Passenger.isValidName(name)) {
            System.out.println(red("  " + Passenger.NAME_RULE));
            name = readText("  Full name: ").replaceAll("\\s+", " ");
        }
        double wallet = readDouble("  Opening wallet balance (Rs.)", 10000);
        while (wallet < 0 || wallet > BookingAndGateService.MAX_TOP_UP) {
            System.out.println(red(String.format("  Enter 0 to Rs.%,.0f.", BookingAndGateService.MAX_TOP_UP)));
            wallet = readDouble("  Opening wallet balance (Rs.)", 10000);
        }
        return service.registerPassenger(name, wallet, 0);
    }

    private void topUp() {
        Passenger passenger = pickPassenger("Add money for which passenger?");
        if (passenger != null) {
            PassengerMenu.topUp(service, passenger);
        }
    }

    private void addFlight() {
        String id = readText("  Flight ID", service.nextFlightId()).toUpperCase();
        while (!id.matches(Flight.ID_PATTERN) || service.findFlight(id) != null) {
            System.out.println(red("  Use a new ID like " + service.nextFlightId() + " (SN and 3 or 4 digits)."));
            id = readText("  Flight ID", service.nextFlightId()).toUpperCase();
        }
        String from = readCity("  From: ", null);
        String to = readCity("  To: ", from);
        LocalDateTime departure = readFutureTime("  Departure in IST (dd-MM-yyyy HH:mm)",
                LocalDateTime.now().plusDays(1).withHour(10).withMinute(0).withSecond(0).withNano(0));
        int duration = readInRange("  Duration in minutes", 120, 15, Flight.MAX_DURATION);
        double fare = readFare(4000);
        Flight flight = service.addFlight(id, from, to, Flight.MAX_SEATS, fare, departure, duration);
        System.out.println(green("  Added:") + "\n  " + FLIGHT_HEADER + "\n  " + flightLine(flight));
    }

    private void rescheduleFlight() {
        Flight flight = pickFlight("Which flight?", service.getBookableFlights());
        if (flight == null) {
            return;
        }
        LocalDateTime departure = readFutureTime("  Scheduled departure in IST (dd-MM-yyyy HH:mm)", flight.getDeparture());
        int delay = readInRange("  Delay in minutes", flight.getDelayMinutes(), 0, Flight.MAX_DELAY);
        double fare = readFare(flight.getBaseFare());
        service.updateFlight(flight, departure, delay, fare);
        System.out.println(green("  Updated:") + "\n  " + FLIGHT_HEADER + "\n  " + flightLine(flight));
    }

    private void cancelFlight() {
        Flight flight = pickFlight("Cancel which flight?", service.getBookableFlights());
        if (flight != null && confirm("  Cancel " + flight.getFlightId() + " and fully refund every passenger?")) {
            service.cancelFlight(flight).forEach(line -> System.out.println("  " + line));
        }
    }

    private void deletePassenger() {
        Passenger passenger = pickPassenger("Delete which passenger?");
        if (passenger != null && confirm("  Delete " + passenger + " and cancel their upcoming tickets?")) {
            service.deletePassenger(passenger).forEach(line -> System.out.println("  " + line));
        }
    }

    private void exportCsv() {
        try {
            File file = TicketFiles.exportBookings(service.findBookings(null));
            double[] check = TicketFiles.readBookingsCsv(file);
            System.out.println(green("  Exported to " + file.getPath()));
            System.out.printf("  Read back: %.0f rows, %.0f confirmed, Rs.%,.2f confirmed revenue.%n",
                    check[0], check[1], check[2]);
        } catch (IOException e) {
            System.out.println(red("  FILE ERROR: " + e.getMessage()));
        }
    }

    // rows: passenger_id,flight_id,class; a reader thread feeds two booking counters
    private void bulkBooking() throws InterruptedException {
        String path = readText("  CSV file", "samples/bulk-booking.csv");
        File file = new File(path);
        if (!file.isFile()) {
            System.out.println(red("  File not found: " + path));
            return;
        }
        new BulkBookingProcessor(service).process(file);
    }

    // the board runs on a daemon thread; main waits for Enter, then interrupts and joins it
    private void liveBoard() throws InterruptedException {
        FlightMonitoringDaemon board = new FlightMonitoringDaemon(service, ConsoleInput.arrowKeys() ? 1000 : 5000);
        board.start();
        ConsoleInput.waitForEnter();
        board.interrupt();
        board.join();
        System.out.println("  " + board.getName() + " thread: daemon=" + board.isDaemon() + ", priority="
                + board.getPriority() + ", state=" + board.getState());
    }

    private static String readCity(String prompt, String notSameAs) {
        while (true) {
            String city = readText(prompt).replaceAll("\\s+", " ");
            if (!Passenger.isValidName(city)) {
                System.out.println(red("  City names use letters only."));
            } else if (city.equalsIgnoreCase(notSameAs)) {
                System.out.println(red("  From and To must be different."));
            } else {
                return city;
            }
        }
    }

    private static int readInRange(String prompt, int defaultValue, int min, int max) {
        int value = readInt(prompt, defaultValue);
        while (value < min || value > max) {
            System.out.println(red("  Enter " + min + " to " + max + "."));
            value = readInt(prompt, defaultValue);
        }
        return value;
    }

    private static double readFare(double defaultValue) {
        double fare = readDouble("  Base economy fare (Rs.)", defaultValue);
        while (fare < Flight.MIN_FARE || fare > Flight.MAX_FARE) {
            System.out.println(red(String.format("  Enter Rs.%,.0f to Rs.%,.0f.", Flight.MIN_FARE, Flight.MAX_FARE)));
            fare = readDouble("  Base economy fare (Rs.)", defaultValue);
        }
        return fare;
    }

    private static LocalDateTime readFutureTime(String prompt, LocalDateTime defaultValue) {
        while (true) {
            try {
                LocalDateTime time = LocalDateTime.parse(readText(prompt, defaultValue.format(INPUT_TIME)), INPUT_TIME);
                if (time.isAfter(LocalDateTime.now()) && time.isBefore(LocalDateTime.now().plusDays(365))) {
                    return time;
                }
                System.out.println(red("  The time must be in the future and within 365 days."));
            } catch (DateTimeParseException e) {
                System.out.println(red("  Use a real date as dd-MM-yyyy HH:mm, for example 25-12-2026 09:30."));
            }
        }
    }
}
