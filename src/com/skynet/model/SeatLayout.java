package com.skynet.model;

import java.util.ArrayList;
import java.util.List;

public final class SeatLayout {
    public static final String COLUMNS = "ABCDEF";

    private SeatLayout() {
    }

    public static List<String> seatsFor(int totalSeats) {
        List<String> seats = new ArrayList<>();
        for (int i = 0; i < totalSeats; i++) {
            seats.add(seatAt(i / COLUMNS.length() + 1, i % COLUMNS.length()));
        }
        return seats;
    }

    public static int rowsFor(int totalSeats) {
        return (totalSeats + COLUMNS.length() - 1) / COLUMNS.length();
    }

    public static String seatAt(int row, int column) {
        return COLUMNS.charAt(column) + String.valueOf(row);
    }

    public static String normalize(String input) {
        String text = input.trim().toUpperCase();
        if (text.length() >= 2 && Character.isDigit(text.charAt(0))) {
            String digits = text.substring(0, text.length() - 1);
            text = text.charAt(text.length() - 1) + digits;
        }
        if (text.length() >= 2 && Character.isLetter(text.charAt(0))) {
            try {
                return text.charAt(0) + String.valueOf(Integer.parseInt(text.substring(1)));
            } catch (NumberFormatException e) {
                return text;
            }
        }
        return text;
    }

    public static String typeOf(String seat) {
        switch (seat.charAt(0)) {
            case 'A':
            case 'F':
                return "Window";
            case 'C':
            case 'D':
                return "Aisle";
            default:
                return "Middle";
        }
    }
}
