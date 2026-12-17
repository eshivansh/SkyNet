package com.skynet.ui;

import com.skynet.enums.FareClass;
import com.skynet.enums.LoyaltyTier;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;
import com.skynet.service.BookingAndGateService;
import com.skynet.service.FareRule;
import com.skynet.service.FlightReportService;
import com.skynet.util.CollectionUtils;
import com.skynet.util.Pair;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import static com.skynet.ui.ConsoleInput.readDouble;
import static com.skynet.ui.ConsoleInput.readInt;
import static com.skynet.ui.ConsoleInput.readOption;
import static com.skynet.ui.ConsoleInput.readText;

/** The admin's reports, built with lambdas, streams and generics. */
public final class ReportMenu {
    // tickets per page in option 4
    private static final int PAGE_SIZE = 5;

    private ReportMenu() {
    }

    public static void open(BookingAndGateService service) {
        FlightReportService reports = new FlightReportService(service);
        while (true) {
            printMenu();
            int choice = readInt("Enter choice: ");
            if (choice == 0) {
                return;
            }
            try {
                handleChoice(choice, service, reports);
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println("  ERROR: " + e.getMessage());
            }
        }
    }

    private static void printMenu() {
        System.out.println("\n---------- REPORTS ----------");
        System.out.println(" 1. Flights from a city");
        System.out.println(" 2. All cities SkyNet flies to");
        System.out.println(" 3. Top passengers by wallet");
        System.out.println(" 4. Bookings, page by page");
        System.out.println(" 5. Revenue per flight");
        System.out.println(" 6. Passengers per loyalty tier");
        System.out.println(" 7. Find flights by seats and budget");
        System.out.println(" 8. Fare calculator");
        System.out.println(" 9. Lazy evaluation demo");
        System.out.println(" 10. Generics demo");
        System.out.println(" 0. Back");
    }

    private static void handleChoice(int choice, BookingAndGateService service, FlightReportService reports) {
        switch (choice) {
            case 1: printFlights(reports.flightsFrom(readText("From city: "))); break;
            case 2: showCities(reports); break;
            case 3: showTopPassengers(reports); break;
            case 4: showTicketPages(reports); break;
            case 5: showRevenue(reports); break;
            case 6: showTiers(reports); break;
            case 7: findFlights(reports); break;
            case 8: fareCalculator(service); break;
            case 9: lazyDemo(reports); break;
            case 10: genericsDemo(service, reports); break;
            default: System.out.println("  Please choose a number from the menu.");
        }
    }

    private static void printFlights(List<Flight> flights) {
        if (flights.isEmpty()) {
            System.out.println("  No matching flights.");
            return;
        }
        System.out.println("\n  Flight  Route                    Free  Economy fare");
        flights.forEach(f -> System.out.printf("  %-7s %-24s %4d  Rs.%,.2f%n", f.getFlightId(),
                f.getSource() + " -> " + f.getDestination(), f.getAvailableSeats(), f.getFare(FareClass.ECONOMY)));
    }

    private static void showCities(FlightReportService reports) {
        List<String> cities = reports.allCities();
        Consumer<String> printer = System.out::println;
        System.out.println("  SkyNet flies between " + cities.size() + " cities:");
        cities.stream().map(city -> "   - " + city).forEach(printer);
    }

    private static void showTopPassengers(FlightReportService reports) {
        int count = readInt("How many passengers: ");
        int rank = 1;
        for (Passenger p : reports.topByWallet(count)) {
            System.out.printf("  %d. %-18s %-9s Rs.%,.2f%n", rank, p.getName(), p.getTier(), p.getWalletBalance());
            rank++;
        }
    }

    /** Pages through all tickets: n = next, p = previous, q = quit. */
    private static void showTicketPages(FlightReportService reports) {
        int pages = reports.pageCount(PAGE_SIZE);
        int page = 1;
        while (true) {
            List<Ticket> tickets = reports.ticketPage(page, PAGE_SIZE);
            System.out.println("\n  Page " + page + " of " + pages);
            if (tickets.isEmpty()) {
                System.out.println("  No bookings yet.");
                return;
            }
            tickets.forEach(t -> System.out.printf("  %-9s %-18s %-7s %-9s %s%n", t.getTicketId(),
                    t.getPassenger().getName(), t.getFlight().getFlightId(), t.getFareClass(), t.getStatus()));
            String answer = readText("n = next, p = previous, q = quit: ").toLowerCase();
            if (answer.equals("q")) {
                return;
            } else if (answer.equals("n") && page < pages) {
                page++;
            } else if (answer.equals("p") && page > 1) {
                page--;
            } else {
                System.out.println("  Already on the " + (answer.equals("n") ? "last" : "first") + " page.");
            }
        }
    }

    private static void showRevenue(FlightReportService reports) {
        System.out.println("\n  Flight  Booked  Occupancy  Revenue (confirmed tickets)");
        for (Pair<Flight, Double> row : reports.revenueByFlight()) {
            Flight f = row.getFirst();
            double occupancy = 100.0 * f.getBookedSeats() / f.getTotalSeats();
            System.out.printf("  %-7s %3d/%-3d %8.1f%%  Rs.%,.2f%n", f.getFlightId(), f.getBookedSeats(),
                    f.getTotalSeats(), occupancy, row.getSecond());
        }
    }

    private static void showTiers(FlightReportService reports) {
        Map<LoyaltyTier, Long> counts = reports.passengersPerTier();
        counts.forEach((tier, count) -> System.out.printf("  %-9s %2d passenger(s)%n", tier, count));
    }

    /** Two Predicates joined with and(). */
    private static void findFlights(FlightReportService reports) {
        int minSeats = readInt("Minimum free seats: ");
        double budget = readDouble("Maximum economy fare (Rs.): ");
        Predicate<Flight> hasSeats = f -> f.getAvailableSeats() >= minSeats;
        Predicate<Flight> withinBudget = f -> f.getFare(FareClass.ECONOMY) <= budget;
        printFlights(reports.findFlights(hasSeats.and(withinBudget)));
    }

    /** Applies the chosen FareRules one by one, then shows that joining them with reduce() gives the same fare. */
    private static void fareCalculator(BookingAndGateService service) {
        String flightId = readText("Flight ID: ");
        Flight flight = service.findFlight(flightId);
        if (flight == null) {
            throw new IllegalArgumentException("Flight " + flightId + " not found.");
        }
        FareClass fareClass = FareClass.values()[readOption("Class", FareClass.values().length,
                "1=ECONOMY 2=BUSINESS 3=FIRST")];
        boolean student = readText("Student? (y/n): ").equalsIgnoreCase("y");
        boolean festival = readText("Use festival offer? (y/n): ").equalsIgnoreCase("y");

        FareRule studentDiscount = fare -> fare * 0.90;
        FareRule festivalOffer = (double fare) -> {
            double reduced = fare - 500;
            return Math.max(reduced, 0);
        };
        FareRule gst = FlightReportService::addGst;
        Function<Double, String> money = amount -> String.format("Rs.%,.2f", amount);
        BiFunction<Double, Double, Double> difference = (before, after) -> after - before;

        List<Pair<String, FareRule>> steps = new ArrayList<>();
        if (student) {
            steps.add(new Pair<>("Student discount 10%", studentDiscount));
        }
        if (festival) {
            steps.add(new Pair<>("Festival offer Rs.500 off", festivalOffer));
        }
        steps.add(new Pair<>("GST 5%", gst));

        double base = flight.getFare(fareClass);
        double fare = base;
        System.out.println("\n  Base fare " + flight.getFlightId() + " " + fareClass + ": " + money.apply(base));
        for (Pair<String, FareRule> step : steps) {
            double before = fare;
            fare = step.getSecond().apply(fare);
            System.out.printf("  %-28s %s (%+,.2f)%n", step.getFirst(), money.apply(fare),
                    difference.apply(before, fare));
        }
        FareRule combined = steps.stream()
                .map(Pair::getSecond)
                .reduce(FareRule.noChange(), FareRule::andThen);
        System.out.println("  Final fare: " + money.apply(combined.apply(base)));
    }

    private static void lazyDemo(FlightReportService reports) {
        List<String> names = reports.lazyEvaluationDemo(2);
        UnaryOperator<String> quote = name -> "\"" + name + "\"";
        System.out.println("   Result: " + names.stream().map(quote).collect(Collectors.joining(", ")));
    }

    /** Uses Pair and CollectionUtils with different types to show what generics give. */
    private static void genericsDemo(BookingAndGateService service, FlightReportService reports) {
        List<Flight> flights = service.getAllFlights();

        System.out.println("\n  1) Generic class Pair<A, B> with the diamond operator:");
        Pair<String, Integer> seatInfo = new Pair<>(flights.get(0).getFlightId(), flights.get(0).getAvailableSeats());
        String id = seatInfo.getFirst();
        int seats = seatInfo.getSecond();
        System.out.println("   Pair<String, Integer> " + seatInfo + " -> no casts needed: " + id + " has " + seats
                + " free seats.");

        System.out.println("\n  2) Bounded generic method <T extends Comparable<? super T>> T maxOf(...):");
        System.out.println("   Last city alphabetically: " + CollectionUtils.maxOf(reports.allCities()));
        List<Ticket> tickets = service.getAllTickets();
        if (tickets.isEmpty()) {
            System.out.println("   (Book a ticket to also see the latest Ticket, since Ticket is Comparable<Ticket>.)");
        } else {
            System.out.println("   Latest booking: " + CollectionUtils.maxOf(tickets));
        }

        System.out.println("\n  3) Upper-bounded wildcard sumOf(Collection<? extends Number>):");
        List<Integer> seatCounts = flights.stream().map(Flight::getTotalSeats).collect(Collectors.toList());
        List<Double> baseFares = flights.stream().map(Flight::getBaseFare).collect(Collectors.toList());
        System.out.println("   List<Integer> seats " + seatCounts + " -> total " + (int) CollectionUtils.sumOf(seatCounts));
        System.out.printf("   List<Double> base fares -> total Rs.%,.2f%n", CollectionUtils.sumOf(baseFares));

        System.out.println("\n  4) Lower-bounded wildcard copyInto(Collection<? extends T>, Collection<? super T>):");
        Supplier<List<Object>> listMaker = ArrayList::new;
        List<Object> board = listMaker.get();
        CollectionUtils.copyInto(flights.subList(0, Math.min(2, flights.size())), board);
        CollectionUtils.copyInto(List.of("Gate A1", "Gate B4"), board);
        CollectionUtils.printAll("List<Object> filled with Flights and Strings, printed with Collection<?>", board);

        System.out.println("\n  Type safety: board.add(...) accepts anything, but List<Flight> would reject a String"
                + " at compile time.");
    }
}
