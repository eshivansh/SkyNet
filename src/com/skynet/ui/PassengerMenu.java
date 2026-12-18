package com.skynet.ui;

import com.skynet.concurrency.FlightMonitoringDaemon;
import com.skynet.enums.FareClass;
import com.skynet.enums.FlightStatus;
import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.TicketStatus;
import com.skynet.exception.DatabaseException;
import com.skynet.exception.FlightOverbookedException;
import com.skynet.exception.InsufficientWalletBalanceException;
import com.skynet.io.TicketFiles;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.SeatHold;
import com.skynet.model.SeatLayout;
import com.skynet.model.Ticket;
import com.skynet.service.BookingAndGateService;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.skynet.ui.ConsoleInput.confirm;
import static com.skynet.ui.ConsoleInput.green;
import static com.skynet.ui.ConsoleInput.pick;
import static com.skynet.ui.ConsoleInput.readDouble;
import static com.skynet.ui.ConsoleInput.readInt;
import static com.skynet.ui.ConsoleInput.readText;
import static com.skynet.ui.ConsoleInput.red;
import static com.skynet.ui.ConsoleInput.yellow;

// gets only the logged-in Passenger, so a passenger can reach only their own data
public class PassengerMenu {
    static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE dd MMM HH:mm");
    static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm 'IST'");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE dd MMM");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    static final String FLIGHT_HEADER = String.format("%-6s %-22s %-16s  %-5s  %-10s %s",
            "Flight", "Route", "Departs (IST)", "Time", "Seats", "Base fare");
    static final String TICKET_HEADER = String.format("%-9s %-16s %-6s %-20s %-16s  %-8s %-5s %s",
            "Ticket", "Traveller", "Flight", "Route", "Departs (IST)", "Class", "Seat", "Status");
    private static final String STATUS_HEADER = String.format("%-9s %-16s %-6s %-20s %-16s  %-7s %-6s %-5s %s",
            "Ticket", "Traveller", "Flight", "Route", "Departs (IST)", "Arrives", "Delay", "Seat", "Flight status");
    private static final List<String> OPTIONS = Arrays.asList("My flight status", "Search and book flights",
            "Book tickets (1 to 9 travellers)", "My tickets", "Cancel a ticket", "Boarding pass", "My account and tier",
            "Add money to wallet");

    private final BookingAndGateService service;
    private final String myId;

    public PassengerMenu(BookingAndGateService service, Passenger me) {
        this.service = service;
        this.myId = me.getPassengerId();
    }

    public void open() {
        while (true) {
            Passenger me = service.findPassenger(myId);
            if (me == null) {
                return;
            }
            ConsoleInput.header(String.format("PASSENGER  %s (%s, %s)   Wallet Rs.%,.2f", me.getName(),
                    me.getPassengerId(), me.getTier(), me.getWalletBalance()));
            int choice = ConsoleInput.menu("What would you like to do?", "Log out", OPTIONS);
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1: flightStatus(me); break;
                    case 2: searchAndBook(me); break;
                    case 3: book(service, me, null); break;
                    case 4: ConsoleInput.showPaged("My tickets", TICKET_HEADER, service.getTicketsOf(me, false),
                            PassengerMenu::ticketLine); break;
                    case 5: cancel(service, service.getTicketsOf(me, true)); break;
                    case 6: boardingPass(service.getTicketsOf(me, true)); break;
                    case 7: account(me); break;
                    default: topUp(service, me);
                }
            } catch (DatabaseException e) {
                handleDatabaseError(service, e);
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(red("  ERROR: " + e.getMessage()));
            }
            ConsoleInput.pause();
        }
    }

    // the passenger's own flights that have not landed yet, with live times and status
    private void flightStatus(Passenger me) {
        LocalDateTime now = LocalDateTime.now();
        List<Ticket> upcoming = service.getTicketsOf(me, true).stream()
                .filter(t -> t.getFlight().getStatus(now) != FlightStatus.LANDED)
                .collect(Collectors.toList());
        ConsoleInput.showPaged("My flights - as of " + now.format(CLOCK), STATUS_HEADER, upcoming, t -> {
            Flight f = t.getFlight();
            String delay = f.getDelayMinutes() > 0 ? "+" + f.getDelayMinutes() + "m" : "-";
            return String.format("%-9s %-16s %-6s %-20s %-16s  %-7s %-6s %-5s %s", t.getTicketId(), t.getTraveller(),
                    f.getFlightId(), f.getRoute(), f.getActualDeparture().format(WHEN), f.getArrival().format(TIME),
                    delay, t.getSeat() == null ? "-" : t.getSeat(),
                    t.getStatus() == TicketStatus.STANDBY ? yellow("On standby") : FlightMonitoringDaemon.statusText(f, now));
        });
    }

    private void searchAndBook(Passenger me) {
        Flight flight = pick("Matching flights", FLIGHT_HEADER, searchFlights(service), PassengerMenu::flightLine);
        if (flight != null) {
            book(service, me, flight);
        }
    }

    private void account(Passenger me) {
        LoyaltyTier tier = me.getTier();
        System.out.printf("%n  %s  %s%n", me.getPassengerId(), me.getName());
        System.out.printf("  Wallet       Rs.%,.2f%n", me.getWalletBalance());
        System.out.printf("  Total spent  Rs.%,.2f  (fares paid minus refunds)%n", me.getTotalSpent());
        System.out.println("  Tier         " + tier + " (" + tier.getDiscountPercent() + "% off every fare)");
        if (tier != LoyaltyTier.VIP) {
            LoyaltyTier next = LoyaltyTier.values()[tier.ordinal() - 1];
            System.out.printf("  Spend Rs.%,.2f more to reach %s (%d%% off).%n", next.getMinSpend() - me.getTotalSpent(),
                    next, next.getDiscountPercent());
        }
        System.out.println("  Active tickets: " + service.getTicketsOf(me, true).size());
    }

    // the methods below are shared with StaffMenu

    static String flightLine(Flight f) {
        Duration d = Duration.ofMinutes(f.getDurationMinutes());
        String seats = f.getAvailableSeats() + "/" + f.getTotalSeats() + " free";
        return String.format("%-6s %-22s %s  %dh%02dm  %-10s Rs.%,.0f", f.getFlightId(), f.getRoute(),
                f.getActualDeparture().format(WHEN), d.toHours(), d.toMinutesPart(), seats, f.getBaseFare());
    }

    static String ticketLine(Ticket t) {
        return String.format("%-9s %-16s %-6s %-20s %s  %-8s %-5s %s", t.getTicketId(), t.getTraveller(),
                t.getFlight().getFlightId(), t.getFlight().getRoute(), t.getFlight().getActualDeparture().format(WHEN),
                t.getFareClass(), t.getSeat() == null ? "-" : t.getSeat(),
                t.getStatus() == TicketStatus.STANDBY && !t.getFlight().isBookable() ? "NOT FLOWN" : t.getStatus());
    }

    // From, To and Date are each picked from a list or left as "Any"
    static List<Flight> searchFlights(BookingAndGateService service) {
        List<Flight> flights = service.getBookableFlights();
        String from = pickOrAny("From", flights.stream().map(Flight::getSource).distinct().sorted()
                .collect(Collectors.toList()));
        String to = pickOrAny("To", flights.stream().map(Flight::getDestination).distinct().sorted()
                .collect(Collectors.toList()));
        String day = pickOrAny("Date", flights.stream().map(f -> f.getActualDeparture().toLocalDate()).distinct()
                .sorted().map(d -> d.format(DAY)).collect(Collectors.toList()));

        Predicate<Flight> matches = f -> from == null || f.getSource().equals(from);
        matches = matches.and(f -> to == null || f.getDestination().equals(to));
        matches = matches.and(f -> day == null || f.getActualDeparture().format(DAY).equals(day));
        return flights.stream().filter(matches).collect(Collectors.toList());
    }

    private static String pickOrAny(String title, List<String> options) {
        List<String> withAny = new ArrayList<>(options);
        withAny.add(0, "Any");
        String choice = pick(title, null, withAny, s -> s);
        return choice == null || choice.equals("Any") ? null : choice;
    }

    // one booking for 1-9 travellers (the usual airline limit); the passenger pays for all and each traveller gets their own ticket
    static void book(BookingAndGateService service, Passenger passenger, Flight chosen) {
        Flight flight = chosen != null ? chosen
                : pick("Choose a flight", FLIGHT_HEADER, service.getBookableFlights(), PassengerMenu::flightLine);
        if (flight == null) {
            return;
        }
        List<String> travellers = readTravellers(service, passenger, flight);
        if (travellers == null) {
            return;
        }
        FareClass fareClass = pick("Choose a class for " + flight.getFlightId(),
                String.format("%-8s %-16s %s", "Class", "Per person", "Total for " + travellers.size()),
                Arrays.asList(FareClass.values()), c -> String.format("%-8s Rs.%,-12.2f Rs.%,.2f", c,
                        service.quote(passenger, flight, c), service.quote(passenger, flight, c) * travellers.size()));
        if (fareClass == null) {
            return;
        }
        try {
            service.checkCanBook(passenger, flight, fareClass, travellers);
            System.out.println("\n  How the fare is worked out (per person):");
            service.fareBreakdown(passenger, flight, fareClass).forEach(line -> System.out.println("   " + line));

            List<String> seats = chooseSeats(service, flight, passenger, travellers);
            if (seats == null) {
                service.releaseHolds(passenger, flight);
                System.out.println("  Nothing was booked.");
                return;
            }
            double fare = service.quote(passenger, flight, fareClass);
            long seated = seats.stream().filter(seat -> seat != null).count();
            String cost = String.format("Rs.%,.2f now", fare * seated);
            if (seated < travellers.size()) {
                cost += String.format(" + Rs.%,.2f for the %d on standby, only if they get a seat", fare
                        * (travellers.size() - seated), travellers.size() - seated);
            }
            if (!confirm(String.format("  Book %d ticket(s) on %s: %s?", travellers.size(), flight.getFlightId(), cost))) {
                System.out.println("  Nothing was booked. Chosen seats stay held for you until the timer ends.");
                return;
            }
            LoyaltyTier before = passenger.getTier();
            System.out.println();
            for (Ticket ticket : service.bookGroup(passenger, flight, fareClass, travellers, seats)) {
                System.out.println(green(String.format("  %s  %-16s %s%s", ticket.getTicketId(), ticket.getTraveller(),
                        ticket.getStatus(), ticket.getSeat() == null ? " (paid only if a seat frees up)"
                                : ", seat " + ticket.getSeat())));
            }
            System.out.printf("  %s departs %s IST.  Wallet now Rs.%,.2f%n", flight.getRoute(),
                    flight.getActualDeparture().format(WHEN), passenger.getWalletBalance());
            if (passenger.getTier() != before) {
                System.out.println(green("  Congratulations, " + passenger.getName() + " is now " + passenger.getTier() + "!"));
            }
        } catch (FlightOverbookedException | InsufficientWalletBalanceException e) {
            System.out.println(red("  BOOKING FAILED: " + e.getMessage()));
        }
    }

    private static List<String> readTravellers(BookingAndGateService service, Passenger passenger, Flight flight) {
        int max = BookingAndGateService.MAX_TRAVELLERS;
        int count = readInt("  How many travellers (1-" + max + ")", 1);
        while (count < 1 || count > max) {
            count = readInt("  Choose 1 to " + max + ". How many travellers", 1);
        }
        List<String> names = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            String name = i == 1 ? readText("  Traveller 1 name (0 = back)", passenger.getName())
                    : readText("  Traveller " + i + " name (0 = back): ");
            name = name.trim().replaceAll("\\s+", " ");
            if (name.equals("0")) {
                return null;
            }
            String finalName = name;
            if (!Passenger.isValidName(name)) {
                System.out.println(red("  " + Passenger.NAME_RULE));
                i--;
            } else if (names.stream().anyMatch(finalName::equalsIgnoreCase)) {
                System.out.println(red("  " + name + " is already in this booking."));
                i--;
            } else if (service.hasTicket(passenger, flight, name)) {
                System.out.println(red("  " + name + " already has a ticket on " + flight.getFlightId()
                        + ". One ticket per traveller per flight; enter another traveller."));
                i--;
            } else {
                names.add(name);
            }
        }
        return names;
    }

    // one seat per traveller, each held for 15 minutes; null seat = standby; returns null for back
    private static List<String> chooseSeats(BookingAndGateService service, Flight flight, Passenger passenger,
                                            List<String> travellers) {
        service.releaseHolds(passenger, flight);
        Set<String> taken = service.getBookedSeats(flight);
        Set<String> held = service.getHeldSeats(flight, passenger.getPassengerId());
        List<String> free = service.freeSeats(flight, passenger.getPassengerId());
        int seated = Math.min(free.size(), travellers.size());
        if (seated < travellers.size() && !confirm("  Only " + seated + " seat(s) free. The other "
                + (travellers.size() - seated) + " traveller(s) go on the standby list. Continue?")) {
            return null;
        }
        List<String> seats = new ArrayList<>();
        Set<String> chosen = new HashSet<>();
        for (int i = 0; i < travellers.size(); i++) {
            if (i >= seated) {
                seats.add(null);
                continue;
            }
            String firstFree = free.stream().filter(s -> !chosen.contains(s)).findFirst().orElse(null);
            String seat = SeatMapPrinter.choose(flight, taken, held, chosen, firstFree, travellers.get(i));
            if (seat == null) {
                return null;
            }
            SeatHold hold = service.holdSeat(passenger, flight, seat);
            System.out.printf("  %s (%s) held for %s until %s.%n", seat, SeatLayout.typeOf(seat).toLowerCase(),
                    travellers.get(i), hold.getExpiresAt().format(CLOCK));
            chosen.add(seat);
            seats.add(seat);
        }
        return seats;
    }

    // one traveller of a group can cancel alone; the refund depends on how close departure is
    static void cancel(BookingAndGateService service, List<Ticket> tickets) {
        LocalDateTime now = LocalDateTime.now();
        List<Ticket> open = tickets.stream().filter(t -> t.getFlight().getStatus(now) == FlightStatus.ON_TIME
                || t.getFlight().getStatus(now) == FlightStatus.DELAYED).collect(Collectors.toList());
        Ticket ticket = pick("Choose the ticket to cancel (boarding has not started)", TICKET_HEADER, open,
                PassengerMenu::ticketLine);
        if (ticket == null) {
            return;
        }
        int percent = BookingAndGateService.refundPercent(ticket.getFlight());
        String refund = ticket.getStatus() == TicketStatus.CONFIRMED
                ? String.format("%d%% refund Rs.%,.2f%s", percent, ticket.getFare() * percent / 100,
                        percent < 90 ? ", late cancellation under 24 h" : "") : "no charge";
        if (confirm("  Cancel " + ticket.getTicketId() + " for " + ticket.getTraveller() + " (" + refund + ")?")) {
            System.out.println(green("  " + service.cancelTicket(ticket)));
        }
    }

    static void boardingPass(List<Ticket> tickets) {
        List<Ticket> confirmed = tickets.stream().filter(t -> t.getStatus() == TicketStatus.CONFIRMED)
                .collect(Collectors.toList());
        Ticket ticket = pick("Choose a confirmed ticket", TICKET_HEADER, confirmed, PassengerMenu::ticketLine);
        if (ticket == null) {
            return;
        }
        try {
            File file = TicketFiles.writeBoardingPass(ticket);
            System.out.println();
            System.out.print(TicketFiles.read(file));
            System.out.println("  Saved to " + file.getPath());
        } catch (IOException e) {
            System.out.println(red("  FILE ERROR: " + e.getMessage()));
        }
    }

    static void topUp(BookingAndGateService service, Passenger passenger) {
        double amount = readDouble("  Amount to add (Rs.)", 5000);
        System.out.println(green(String.format("  Wallet is now Rs.%,.2f", service.topUpWallet(passenger, amount))));
    }

    // after a failed save, reload from MySQL so memory matches the database
    public static void handleDatabaseError(BookingAndGateService service, DatabaseException e) {
        System.out.println(red("  DATABASE ERROR: " + e.getMessage() + ". The last step may not be saved;"
                + " data is reloaded from MySQL, so check it again."));
        try {
            service.refresh();
        } catch (DatabaseException again) {
            System.out.println(red("  MySQL is not reachable. Restart the app when it is back."));
        }
    }
}
