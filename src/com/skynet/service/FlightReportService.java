package com.skynet.service;

import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.TicketStatus;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;
import com.skynet.util.Pair;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Read-only reports built with streams and lambdas, used by the Reports menu. */
public class FlightReportService {
    private final BookingAndGateService service;

    public FlightReportService(BookingAndGateService service) {
        this.service = service;
    }

    /** Flights that pass any condition; the caller passes the condition as a lambda. */
    public List<Flight> findFlights(Predicate<Flight> condition) {
        return service.getAllFlights().stream()
                .filter(condition)
                .collect(Collectors.toList());
    }

    /** Flights leaving from a city (upper or lower case does not matter). */
    public List<Flight> flightsFrom(String city) {
        return findFlights(f -> f.getSource().equalsIgnoreCase(city.trim()));
    }

    /** Every source and destination city, once each, A to Z. */
    public List<String> allCities() {
        List<Flight> flights = service.getAllFlights();
        return Stream.concat(flights.stream().map(Flight::getSource), flights.stream().map(Flight::getDestination))
                .map(String::trim)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    /** The passengers with the most money in their wallets. */
    public List<Passenger> topByWallet(int count) {
        return service.getAllPassengers().stream()
                .sorted(Comparator.comparingDouble(Passenger::getWalletBalance).reversed())
                .limit(count)
                .collect(Collectors.toList());
    }

    /** One page of tickets: skip the earlier pages, then take pageSize. Pages start at 1. */
    public List<Ticket> ticketPage(int page, int pageSize) {
        return service.getAllTickets().stream()
                .skip((long) (page - 1) * pageSize)
                .limit(pageSize)
                .collect(Collectors.toList());
    }

    public int pageCount(int pageSize) {
        int tickets = service.getAllTickets().size();
        return Math.max(1, (tickets + pageSize - 1) / pageSize);
    }

    /** Each flight with the money from its confirmed tickets, highest first. */
    public List<Pair<Flight, Double>> revenueByFlight() {
        List<Ticket> confirmed = service.getAllTickets().stream()
                .filter(t -> t.getStatus() == TicketStatus.CONFIRMED)
                .collect(Collectors.toList());
        return service.getAllFlights().stream()
                .map(f -> new Pair<>(f, confirmed.stream()
                        .filter(t -> t.getFlight() == f)
                        .mapToDouble(Ticket::getFare)
                        .sum()))
                .sorted((a, b) -> Double.compare(b.getSecond(), a.getSecond()))
                .collect(Collectors.toList());
    }

    /** How many passengers each tier has. EnumMap keeps the tiers in VIP to SILVER order. */
    public Map<LoyaltyTier, Long> passengersPerTier() {
        return service.getAllPassengers().stream()
                .collect(Collectors.groupingBy(Passenger::getTier, () -> new EnumMap<>(LoyaltyTier.class),
                        Collectors.counting()));
    }

    /** Shows that a stream does nothing until a terminal operation (collect) runs, and that limit() stops it early. */
    public List<String> lazyEvaluationDemo(int limit) {
        List<Passenger> passengers = service.getAllPassengers();
        AtomicInteger checked = new AtomicInteger();
        System.out.println("   Building: filter(tier GOLD or better) -> map(name to upper case) -> limit(" + limit + ")");
        Stream<String> pipeline = passengers.stream()
                .filter(p -> {
                    checked.incrementAndGet();
                    System.out.println("     filter  " + p.getName() + " (" + p.getTier() + ")");
                    return p.getTier().getRank() <= LoyaltyTier.GOLD.getRank();
                })
                .map(p -> {
                    System.out.println("     map     " + p.getName());
                    return p.getName().toUpperCase();
                })
                .limit(limit);
        System.out.println("   Pipeline built and nothing ran yet: intermediate operations are lazy.");
        System.out.println("   Now calling collect(), the terminal operation:");
        List<String> result = pipeline.collect(Collectors.toList());
        System.out.println("   Each passenger went through filter and map one at a time, and limit() stopped the");
        System.out.println("   stream after " + checked.get() + " of " + passengers.size() + " passengers.");
        return result;
    }

    /** Adds 5% GST. Used as a method reference (FlightReportService::addGst) in the fare calculator. */
    public static double addGst(double fare) {
        return fare * 1.05;
    }
}
