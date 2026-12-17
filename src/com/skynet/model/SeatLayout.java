package com.skynet.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Seats are numbered row by row, six per row: A1 B1 C1 D1 E1 F1, then A2 B2 ... */
public final class SeatLayout {
    public static final String COLUMNS = "ABCDEF";
    private static final Pattern SEAT = Pattern.compile("([A-F])0*(\\d{1,3})");

    private SeatLayout() {
    }

    /** All seat numbers of a flight, in order. A 5-seat flight has A1 to E1 only. */
    public static List<String> seatsFor(int totalSeats) {
        List<String> seats = new ArrayList<>();
        for (int i = 0; i < totalSeats; i++) {
            seats.add(seatAt(i / COLUMNS.length() + 1, i % COLUMNS.length()));
        }
        return seats;
    }

    /** Rows needed for this many seats, rounded up. */
    public static int rowsFor(int totalSeats) {
        return (totalSeats + COLUMNS.length() - 1) / COLUMNS.length();
    }

    /** Column 0 = A ... 5 = F; rows start at 1. */
    public static String seatAt(int row, int column) {
        return COLUMNS.charAt(column) + String.valueOf(row);
    }

    /** "a01" and " A1 " both become "A1". */
    public static String normalize(String input) {
        String text = input.trim().toUpperCase(Locale.ROOT);
        Matcher m = SEAT.matcher(text);
        return m.matches() ? m.group(1) + Integer.parseInt(m.group(2)) : text;
    }

    /** A and F are by the windows, C and D by the aisle, B and E in the middle. */
    public static String typeOf(String seat) {
        switch (seat.charAt(0)) {
            case 'A':
            case 'F':
                return "WINDOW";
            case 'C':
            case 'D':
                return "AISLE";
            default:
                return "MIDDLE";
        }
    }
}
