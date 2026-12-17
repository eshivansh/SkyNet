package com.skynet.ui;

import com.skynet.concurrency.BookingCounterSimulation;
import com.skynet.concurrency.FlightMonitoringDaemon;
import com.skynet.concurrency.ThreadLifecycleDemo;
import com.skynet.enums.FareClass;
import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.Permission;
import com.skynet.enums.SeatStatus;
import com.skynet.exception.AccessDeniedException;
import com.skynet.exception.FlightOverbookedException;
import com.skynet.exception.InsufficientWalletBalanceException;
import com.skynet.io.BoardingPassPrinter;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.SeatLayout;
import com.skynet.model.Ticket;
import com.skynet.security.Session;
import com.skynet.service.BookingAndGateService;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;

import static com.skynet.ui.ConsoleInput.readDouble;
import static com.skynet.ui.ConsoleInput.readInt;
import static com.skynet.ui.ConsoleInput.readOption;
import static com.skynet.ui.ConsoleInput.readText;

/**
 * Every action in the menus, for all three roles. RoleMenu decides which ones a role sees.
 * A passenger acts only for themselves: where staff are asked for a passenger ID,
 * the passenger's own ID is used instead.
 */
public class AirlineActions {
    // static: one monitor for the whole app, still running after the user goes back to the start screen
    private static FlightMonitoringDaemon monitor = null;

    private final Session session;
    private final BookingAndGateService service;
    private final DatabaseOptions database;

    public AirlineActions(Session session, BookingAndGateService service, DatabaseOptions database) {
        this.session = session;
        this.service = service;
        this.database = database;
    }

    // ---------- flights ----------

    public void viewFlights() {
        System.out.println("\n  Flight  Route                    Seats  Free  Standby  Economy fare");
        for (Flight f : service.getAllFlights()) {
            System.out.printf("  %-7s %-24s %5d %5d %8d  Rs.%,.2f%n", f.getFlightId(),
                    f.getSource() + " -> " + f.getDestination(), f.getTotalSeats(), f.getAvailableSeats(),
                    service.getStandbyCount(f.getFlightId()), f.getFare(FareClass.ECONOMY));
        }
    }

    public void addFlight() {
        String id = readText("Flight ID (e.g. SN505): ");
        String from = readText("From: ");
        String to = readText("To: ");
        int seats = readInt("Number of seats: ");
        double fare = readDouble("Base fare (Rs.): ");
        Flight flight = service.addFlight(id, from, to, seats, fare);
        System.out.println("  Added " + flight);
    }

    // ---------- passengers ----------

    /** Registers a passenger and shows the three latest registrations. */
    public void registerPassenger() {
        String name = readText("Name: ");
        LoyaltyTier tier = LoyaltyTier.values()[readOption("Tier", LoyaltyTier.values().length,
                "1=VIP 2=PLATINUM 3=GOLD 4=SILVER")];
        double wallet = readDouble("Wallet balance (Rs.): ");
        Passenger p = service.registerPassenger(name, tier, wallet);
        System.out.println("  Registered " + p);
        System.out.println("  Latest registrations:");
        printPassengers(service.getRecentPassengers(3));
    }

    public void viewPassengers() {
        printPassengers(service.getAllPassengers());
    }

    public void findPassenger() {
        String id = readText("Passenger ID: ");
        Optional<Passenger> passenger = service.lookupPassenger(id);
        if (passenger.isPresent()) {
            printPassengers(List.of(passenger.get()));
        } else {
            System.out.println("  Passenger " + id + " not found.");
        }
    }

    /** Passenger: their details, wallet and number of active tickets. */
    public void myAccount() {
        Passenger me = service.lookupPassenger(session.getPassengerId())
                .orElseThrow(() -> new IllegalStateException("Passenger " + session.getPassengerId() + " was not found."));
        long active = service.getAllTickets().stream()
                .filter(t -> t.isActive() && t.getPassenger().getPassengerId().equals(me.getPassengerId()))
                .count();
        System.out.println("\n  Passenger ID : " + me.getPassengerId());
        System.out.println("  Name         : " + me.getName());
        System.out.println("  Loyalty tier : " + me.getTier());
        System.out.printf("  Wallet       : Rs.%,.2f%n", me.getWalletBalance());
        System.out.println("  Active tickets: " + active);
    }

    public void topUpWallet() {
        String passengerId = passengerFor(Permission.TOP_UP_ANY_WALLET);
        double amount = readDouble("Amount to add (Rs.): ");
        double balance = service.topUpWallet(passengerId, amount);
        System.out.printf("  Wallet is now Rs.%,.2f.%n", balance);
    }

    public void updateWallet() {
        String id = readText("Passenger ID: ");
        double balance = readDouble("New wallet balance (Rs.): ");
        Passenger p = service.setWalletBalance(id, balance);
        System.out.printf("  Updated %s, wallet is now Rs.%,.2f.%n", p, p.getWalletBalance());
    }

    public void deletePassenger() {
        for (String message : service.deletePassenger(readText("Passenger ID to delete: "))) {
            System.out.println("  " + message);
        }
    }

    public void searchByName() {
        database.searchByName();
    }

    // ---------- tickets ----------

    /** Flight and class, then the seat map, then a seat. A full flight offers standby instead. */
    public void bookTicket() {
        String passengerId = passengerFor(Permission.ALL_TICKETS);
        Flight flight = askFlight("Flight ID (e.g. SN101): ");
        FareClass fareClass = FareClass.values()[readOption("Class", FareClass.values().length,
                "1=ECONOMY 2=BUSINESS 3=FIRST")];
        Map<String, SeatStatus> seats = service.getSeatMap(flight.getFlightId());
        SeatMapPrinter.print(flight, seats);

        String seat = null;
        if (!seats.containsValue(SeatStatus.AVAILABLE)) {
            System.out.println("\nNo seats are free on " + flight.getFlightId() + ".");
            if (!yes("Join the standby list instead? (Y/N): ")) {
                System.out.println("  Nothing was booked.");
                return;
            }
        } else {
            seat = chooseSeat(seats, flight, fareClass);
            if (seat == null) {
                System.out.println("  Nothing was booked.");
                return;
            }
        }
        try {
            Ticket t = service.bookTicket(passengerId, flight.getFlightId(), fareClass, seat);
            String seatText = t.getSeat() == null ? "" : ", seat " + t.getSeat();
            System.out.printf("%n  %s is %s%s, fare Rs.%,.2f%n", t.getTicketId(), t.getStatus(), seatText, t.getFare());
        } catch (FlightOverbookedException | InsufficientWalletBalanceException e) {
            System.out.println("  BOOKING FAILED: " + e.getMessage());
        } finally {
            System.out.println("  (booking request finished)");
        }
    }

    /** Asks for a seat until the user confirms an AVAILABLE one. Returns null if they enter 0. */
    private String chooseSeat(Map<String, SeatStatus> seats, Flight flight, FareClass fareClass) {
        while (true) {
            String input = readText("\nEnter seat number (0 to cancel): ");
            if (input.equals("0")) {
                return null;
            }
            String seat = SeatLayout.normalize(input);
            SeatStatus status = seats.get(seat);
            if (status == null) {
                System.out.println("There is no seat " + seat + " on this flight.");
                continue;
            }
            System.out.println("\nSeat " + seat + " is " + status + ".");
            if (status != SeatStatus.AVAILABLE) {
                System.out.println("Please choose another seat.");
                continue;
            }
            System.out.println("Seat Type: " + SeatLayout.typeOf(seat));
            System.out.printf("Fare: Rs.%,.2f%n", flight.getFare(fareClass));
            if (yes("\nConfirm selection? (Y/N): ")) {
                return seat;
            }
        }
    }

    /** Admin: shows the seat map and blocks or unblocks one seat. */
    public void blockSeat() {
        Flight flight = askFlight("Flight ID: ");
        SeatMapPrinter.print(flight, service.getSeatMap(flight.getFlightId()));
        String seat = readText("\nSeat to block or unblock (0 to cancel): ");
        if (seat.equals("0")) {
            return;
        }
        System.out.println("  " + service.toggleSeatBlock(flight.getFlightId(), seat));
    }

    /** A passenger can cancel only their own tickets (checked in ticketFor). */
    public void cancelTicket() {
        Ticket ticket = ticketFor(readText("Ticket ID (e.g. TKT-1001): "));
        System.out.println("  " + service.cancelTicket(ticket.getTicketId()));
    }

    /** Staff see every booking plus totals; a passenger sees only their own. */
    public void viewBookings() {
        boolean all = session.can(Permission.VIEW_ALL_BOOKINGS);
        database.viewBookings(all ? null : session.getPassengerId(), all);
    }

    public void findTicketFlight() {
        Ticket ticket = ticketFor(readText("Ticket ID: "));
        System.out.printf("  %s belongs to %s (%s -> %s), passenger %s, status %s.%n",
                ticket.getTicketId(), ticket.getFlight().getFlightId(), ticket.getFlight().getSource(),
                ticket.getFlight().getDestination(), ticket.getPassenger().getName(), ticket.getStatus());
    }

    /** Writes the pass to a text file, then reads the file back to show it. */
    public void printBoardingPass() {
        Ticket ticket = ticketFor(readText("Ticket ID (e.g. TKT-1001): "));
        try {
            File file = BoardingPassPrinter.write(ticket);
            System.out.println();
            System.out.print(BoardingPassPrinter.read(ticket.getTicketId()));
            System.out.println("  Saved to " + file.getPath());
        } catch (IOException e) {
            System.out.println("  FILE ERROR: " + e.getMessage());
        }
    }

    public void viewStandbyList() {
        String flightId = readText("Flight ID: ");
        List<Ticket> list = service.getStandbyList(flightId);
        if (list.isEmpty()) {
            System.out.println("  Nobody is on standby.");
            return;
        }
        System.out.println("  Standby list, best first (tier, then class, then booking time):");
        int rank = 1;
        for (Ticket t : list) {
            System.out.printf("  %d. %s %-18s %-9s %-9s booked %s%n", rank, t.getTicketId(), t.getPassenger().getName(),
                    t.getPassenger().getTier(), t.getFareClass(), t.getBookedAt().withNano(0));
            rank++;
        }
    }

    public void viewBoardingOrder() {
        String flightId = readText("Flight ID: ");
        Queue<Ticket> queue = service.getBoardingQueue(flightId);
        if (queue.isEmpty()) {
            System.out.println("  No confirmed passengers yet.");
            return;
        }
        int position = 1;
        // poll() takes the passengers off the queue in boarding order
        while (!queue.isEmpty()) {
            Ticket t = queue.poll();
            System.out.printf("  %d. %-18s %-9s %-9s seat %s%n", position, t.getPassenger().getName(),
                    t.getPassenger().getTier(), t.getFareClass(), t.getSeat());
            position++;
        }
    }

    // ---------- admin tools ----------

    public void viewActivity() {
        System.out.println("\n  Recent activity (newest first):");
        for (String line : service.getRecentActivity()) {
            System.out.println("   - " + line);
        }
    }

    public void openReports() {
        ReportMenu.open(service);
    }

    public void runBookingCounters() throws InterruptedException {
        BookingCounterSimulation.runSimulation(service);
    }

    public void runThreadDemo() throws InterruptedException {
        ThreadLifecycleDemo.runDemo();
    }

    /** Starts the monitor thread, or stops it if it is already running. */
    public void toggleMonitor() throws InterruptedException {
        if (monitor != null && monitor.isAlive()) {
            monitor.interrupt();
            monitor.join();
            return;
        }
        monitor = new FlightMonitoringDaemon(service, 1000);
        System.out.println("  Starting " + monitor.getName() + " | daemon=" + monitor.isDaemon()
                + " | priority=" + monitor.getPriority());
        monitor.start();
        Thread.sleep(3500);
        if (readText("Keep it running in the background? (y/n): ").equalsIgnoreCase("y")) {
            monitor.setIntervalMillis(30000);
            System.out.println("  It will report every 30 s. Choose Flight monitor again to stop it.");
        } else {
            monitor.interrupt();
            monitor.join();
        }
    }

    // ---------- helpers ----------

    /** Reads a flight ID and returns the flight, or stops with an error if it does not exist. */
    private Flight askFlight(String prompt) {
        String flightId = readText(prompt);
        Flight flight = service.findFlight(flightId);
        if (flight == null) {
            throw new IllegalArgumentException("Flight " + flightId + " not found.");
        }
        return flight;
    }

    /** True if the user typed y or Y. */
    private static boolean yes(String prompt) {
        return readText(prompt).equalsIgnoreCase("y");
    }

    /** Staff with the given permission choose the passenger; a passenger always gets their own ID. */
    private String passengerFor(Permission actForAnyone) {
        if (session.can(actForAnyone)) {
            return readText("Passenger ID (e.g. P101): ");
        }
        return session.getPassengerId();
    }

    /** A passenger may only open their own tickets. */
    private Ticket ticketFor(String ticketId) {
        Ticket ticket = service.findTicket(ticketId);
        if (!session.can(Permission.ALL_TICKETS)
                && !ticket.getPassenger().getPassengerId().equals(session.getPassengerId())) {
            throw new AccessDeniedException(ticket.getTicketId() + " is not one of your tickets.");
        }
        return ticket;
    }

    private static void printPassengers(List<Passenger> passengers) {
        System.out.println("\n  ID     Name                Tier       Wallet");
        for (Passenger p : passengers) {
            System.out.printf("  %-6s %-19s %-9s Rs.%,.2f%n", p.getPassengerId(), p.getName(), p.getTier(),
                    p.getWalletBalance());
        }
    }
}
