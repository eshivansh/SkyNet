package com.skynet.ui;

import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.TicketStatus;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;
import com.skynet.service.BookingAndGateService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;


// every report is one stream pipeline over the data in memory
public final class ReportMenu {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE dd MMM yyyy");
    private ReportMenu() {
    }

    public static void open(BookingAndGateService service) {
        while (true) {
            int choice = ConsoleInput.menu("REPORTS", "Back", Arrays.asList("Flights per day", "Revenue per flight",
                    "Top spenders", "Passengers per tier", "Full vs open flights", "Fare statistics", "Busiest route"));
            if (choice == 0) {
                return;
            }
            List<Flight> flights = service.getAllFlights();
            List<Ticket> confirmed = service.getAllTickets().stream()
                    .filter(t -> t.getStatus() == TicketStatus.CONFIRMED)
                    .collect(Collectors.toList());
            switch (choice) {
                case 1: flightsPerDay(flights); break;
                case 2: revenuePerFlight(flights, confirmed); break;
                case 3: topSpenders(service.getAllPassengers()); break;
                case 4: passengersPerTier(service.getAllPassengers()); break;
                case 5: fullVsOpen(flights); break;
                case 6: fareStatistics(confirmed); break;
                default: busiestRoute(confirmed);
            }
        }
    }

    private static void flightsPerDay(List<Flight> flights) {
        Map<LocalDate, Long> perDay = flights.stream()
                .collect(Collectors.groupingBy(f -> f.getActualDeparture().toLocalDate(), TreeMap::new,
                        Collectors.counting()));
        perDay.forEach((day, count) -> System.out.printf("  %-16s %d flight(s)%n", day.format(DAY), count));
    }

    private static void revenuePerFlight(List<Flight> flights, List<Ticket> confirmed) {
        System.out.println("\n  Flight  Booked   Revenue");
        flights.stream()
                .sorted(Comparator.comparingDouble((Flight f) -> revenueOf(f, confirmed)).reversed())
                .forEach(f -> System.out.printf("  %-7s %2d/%-3d  Rs.%,.2f%n", f.getFlightId(), f.getBookedSeats(),
                        f.getTotalSeats(), revenueOf(f, confirmed)));
    }

    private static double revenueOf(Flight flight, List<Ticket> confirmed) {
        return confirmed.stream().filter(t -> t.getFlight() == flight).mapToDouble(Ticket::getFare).sum();
    }

    private static void topSpenders(List<Passenger> passengers) {
        passengers.stream()
                .sorted(Comparator.comparingDouble(Passenger::getTotalSpent).reversed())
                .limit(5)
                .forEach(p -> System.out.printf("  %-18s %-9s Rs.%,.2f%n", p.getName(), p.getTier(), p.getTotalSpent()));
    }

    private static void passengersPerTier(List<Passenger> passengers) {
        Map<LoyaltyTier, Long> counts = passengers.stream()
                .collect(Collectors.groupingBy(Passenger::getTier, TreeMap::new, Collectors.counting()));
        counts.forEach((tier, count) -> System.out.printf("  %-9s %2d passenger(s)%n", tier, count));
    }

    private static void fullVsOpen(List<Flight> flights) {
        Map<Boolean, List<String>> split = flights.stream()
                .filter(Flight::isBookable)
                .collect(Collectors.partitioningBy(f -> f.getAvailableSeats() == 0,
                        Collectors.mapping(Flight::getFlightId, Collectors.toList())));
        System.out.println("  Flights still on sale");
        System.out.println("  Full : " + split.get(true));
        System.out.println("  Open : " + split.get(false));
    }

    private static void fareStatistics(List<Ticket> confirmed) {
        DoubleSummaryStatistics stats = confirmed.stream().collect(Collectors.summarizingDouble(Ticket::getFare));
        if (stats.getCount() == 0) {
            System.out.println("  No confirmed tickets yet.");
            return;
        }
        System.out.printf("  Tickets %d | total Rs.%,.2f | average Rs.%,.2f | min Rs.%,.2f | max Rs.%,.2f%n",
                stats.getCount(), stats.getSum(), stats.getAverage(), stats.getMin(), stats.getMax());
    }

    private static void busiestRoute(List<Ticket> confirmed) {
        confirmed.stream()
                .collect(Collectors.groupingBy(t -> t.getFlight().getRoute(), Collectors.counting()))
                .entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .ifPresentOrElse(e -> System.out.println("  " + e.getKey() + " with " + e.getValue() + " ticket(s)"),
                        () -> System.out.println("  No confirmed tickets yet."));
    }

}
