package com.skynet.service;

import com.skynet.enums.FareClass;
import com.skynet.exception.FlightOverbookedException;
import com.skynet.exception.InsufficientWalletBalanceException;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// demo data dated from today, covering every flight status, standby, refunds and tiers
public final class SampleData {

    private SampleData() {
    }

    public static void load(BookingAndGateService service) {
        LocalDateTime hour = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS);
        flight(service, "SN101", "Delhi", "Mumbai", 60, 4500, hour.plusHours(2), 130);
        flight(service, "SN102", "Mumbai", "Bengaluru", 60, 3800, hour.plusHours(4), 105);
        flight(service, "SN103", "Bengaluru", "Kolkata", 60, 5200, day(1, 6, 0), 150);
        flight(service, "SN104", "Chennai", "Delhi", 60, 6000, day(1, 9, 15), 170);
        flight(service, "SN105", "Delhi", "Goa", 60, 5000, day(1, 18, 30), 150);
        flight(service, "SN106", "Kolkata", "Delhi", 60, 4800, day(2, 6, 40), 140);
        flight(service, "SN107", "Mumbai", "Goa", 60, 3200, day(2, 7, 0), 75);
        flight(service, "SN108", "Delhi", "Mumbai", 60, 4500, day(2, 20, 45), 130);
        flight(service, "SN109", "Hyderabad", "Chennai", 60, 3500, day(3, 11, 10), 80);
        flight(service, "SN110", "Pune", "Delhi", 60, 4200, day(3, 15, 30), 125);
        flight(service, "SN111", "Jaipur", "Mumbai", 60, 3900, day(4, 9, 0), 110);
        flight(service, "SN112", "Delhi", "Hyderabad", 60, 4700, day(5, 13, 20), 135);
        flight(service, "SN113", "Kochi", "Bengaluru", 60, 2900, day(6, 8, 15), 70);
        flight(service, "SN114", "Ahmedabad", "Delhi", 60, 3600, day(8, 19, 0), 95);
        flight(service, "SN115", "Goa", "Mumbai", 60, 3100, day(10, 10, 30), 75);
        flight(service, "SN116", "Lucknow", "Kolkata", 60, 4100, day(15, 7, 45), 105);
        flight(service, "SN117", "Mumbai", "Delhi", 60, 4600, day(1, 21, 0), 130);
        flight(service, "SN118", "Mumbai", "Bengaluru", 60, 3700, day(3, 19, 0), 105);
        flight(service, "SN119", "Delhi", "Goa", 60, 5400, day(4, 10, 15), 150);
        flight(service, "SN120", "Delhi", "Mumbai", 60, 4300, day(6, 7, 30), 130);

        String[][] people = {
            {"Aarav Sharma", "40000", "8000"}, {"Priya Verma", "90000", "120000"},
            {"Rohan Mehta", "35000", "26000"}, {"Ananya Iyer", "80000", "64000"},
            {"Vikram Singh", "45000", "4000"}, {"Sneha Kapoor", "60000", "31000"},
            {"Arjun Nair", "38000", "105000"}, {"Kavya Reddy", "42000", "52000"},
            {"Rahul Gupta", "2000", "0"}, {"Meera Joshi", "50000", "22000"},
            {"Karan Malhotra", "55000", "58000"}, {"Isha Patel", "100000", "140000"},
            {"Dev Bansal", "34000", "3000"}, {"Neha Chawla", "29000", "21000"},
            {"Siddharth Rao", "7000", "1000"}, {"Pooja Desai", "48000", "47000"},
            {"Aditya Kulkarni", "52000", "18500"}, {"Riya Sen", "36000", "9000"},
            {"Manish Tiwari", "61000", "76000"}, {"Simran Kaur", "44000", "33000"},
            {"Harsh Vardhan", "39000", "0"}, {"Tanvi Joshi", "58000", "99000"},
            {"Kabir Khan", "47000", "12000"}, {"Nisha Agarwal", "65000", "51000"}
        };
        for (String[] p : people) {
            service.registerPassenger(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]));
        }

        // a tour company books big groups, so two flights fill up and need a standby list
        Passenger agency = service.registerPassenger("Skyline Tours", 1_500_000, 0);
        groups(service, agency, "SN101", 54);
        groups(service, agency, "SN106", 54);

        // SN101 is sold out with a standby list; P109 cannot afford it
        book(service, "SN101", FareClass.ECONOMY, 101, 103, 105, 113, 118, 121, 110, 104, 112, 109);
        book(service, "SN102", FareClass.BUSINESS, 102, 107, 111);
        book(service, "SN102", FareClass.ECONOMY, 114, 117, 123);
        book(service, "SN103", FareClass.ECONOMY, 106, 116, 119, 124);
        book(service, "SN104", FareClass.FIRST, 112, 122);
        book(service, "SN105", FareClass.ECONOMY, 101, 103, 108, 110, 115, 120);
        book(service, "SN106", FareClass.ECONOMY, 102, 104, 105, 106, 107, 108, 111, 116);
        book(service, "SN108", FareClass.BUSINESS, 119, 124);
        book(service, "SN109", FareClass.ECONOMY, 113, 114, 117);
        book(service, "SN111", FareClass.ECONOMY, 118, 121);
        book(service, "SN114", FareClass.ECONOMY, 122, 123);
        book(service, "SN116", FareClass.FIRST, 102);

        // these become past flights: one in the air, one landed
        Flight inAir = service.findFlight("SN103");
        service.updateFlight(inAir, hour.minusHours(1), 0, 5200);
        Flight landed = service.findFlight("SN104");
        service.updateFlight(landed, hour.minusHours(5), 0, 6000);

        service.updateFlight(service.findFlight("SN102"), hour.plusHours(4), 40, 3800);
        service.updateFlight(service.findFlight("SN110"), day(3, 15, 30), 90, 4200);
        service.cancelFlight(service.findFlight("SN109"));
        for (Ticket t : service.getActiveTickets(null)) {
            if (t.getFlight().getFlightId().equals("SN105") && t.getPassenger().getPassengerId().equals("P115")) {
                service.cancelTicket(t, true);
            }
        }
    }

    private static void flight(BookingAndGateService service, String id, String from, String to, int seats,
                               double fare, LocalDateTime departure, int minutes) {
        service.addFlight(id, from, to, seats, fare, departure, minutes);
    }

    private static void book(BookingAndGateService service, String flightId, FareClass fareClass, int... passengers) {
        for (int number : passengers) {
            try {
                service.bookTicket("P" + number, flightId, fareClass);
            } catch (FlightOverbookedException | InsufficientWalletBalanceException | IllegalStateException e) {
                // a passenger who cannot book (e.g. low wallet) simply gets no ticket
            }
        }
    }

    // groups of at most 9 travellers with made-up names, like a real tour booking
    private static void groups(BookingAndGateService service, Passenger payer, String flightId, int travellers) {
        String[] first = {"Amit", "Bina", "Chetan", "Divya", "Eshan", "Farah", "Gaurav", "Hema", "Imran"};
        String[] last = {"Bose", "Das", "Ghosh", "Jain", "Khanna", "Lal", "Misra"};
        Flight flight = service.findFlight(flightId);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < travellers; i++) {
            names.add(first[i % first.length] + " " + last[i / first.length]);
            if (names.size() == BookingAndGateService.MAX_TRAVELLERS || i == travellers - 1) {
                try {
                    service.bookGroup(payer, flight, FareClass.ECONOMY, names, Arrays.asList(new String[names.size()]));
                } catch (FlightOverbookedException | InsufficientWalletBalanceException e) {
                    throw new IllegalStateException("Sample data: " + e.getMessage());
                }
                names.clear();
            }
        }
    }

    private static LocalDateTime day(int daysAhead, int hour, int minute) {
        return LocalDate.now().plusDays(daysAhead).atTime(hour, minute);
    }
}
