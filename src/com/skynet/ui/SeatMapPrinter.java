package com.skynet.ui;

import com.skynet.enums.SeatStatus;
import com.skynet.model.Flight;
import com.skynet.model.SeatLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Draws the seat map shown when booking, followed by the AVAILABLE / BOOKED / BLOCKED lists. */
public final class SeatMapPrinter {
    private static final String LINE = "=========================================================";
    // width of one seat column
    private static final int CELL = 7;
    // seats per line in the AVAILABLE / BOOKED / BLOCKED lists
    private static final int PER_LINE = 8;

    private SeatMapPrinter() {
    }

    public static void print(Flight flight, Map<String, SeatStatus> seats) {
        System.out.println("\n" + LINE);
        System.out.println("              SKYNET - SEAT SELECTION");
        System.out.println(LINE);
        System.out.println("  Flight " + flight.getFlightId() + "  " + flight.getSource() + " -> " + flight.getDestination());
        System.out.println();
        System.out.println("                    FRONT");
        System.out.println("                     ||");
        System.out.println("          --------------------------------");
        System.out.println("          |          AIRCRAFT            |");
        System.out.println("          --------------------------------");
        System.out.println();

        // column letters, lined up over the seats below them
        StringBuilder header = new StringBuilder("       ");
        for (int col = 0; col < SeatLayout.COLUMNS.length(); col++) {
            header.append(pad(" " + SeatLayout.COLUMNS.charAt(col), col));
        }
        System.out.println(header.toString().replaceAll("\\s+$", ""));
        System.out.println("       " + "-".repeat(46));

        // one line per row: 01 [A1] [B1] ... ; the last row is shorter when the seats run out
        int total = flight.getTotalSeats();
        for (int row = 1; row <= SeatLayout.rowsFor(total); row++) {
            StringBuilder line = new StringBuilder(String.format("%02d     ", row));
            for (int col = 0; col < SeatLayout.COLUMNS.length(); col++) {
                boolean exists = (row - 1) * SeatLayout.COLUMNS.length() + col < total;
                line.append(pad(exists ? "[" + SeatLayout.seatAt(row, col) + "]" : "", col));
            }
            System.out.println(line.toString().replaceAll("\\s+$", ""));
        }

        System.out.println();
        System.out.println(LINE);
        printList("AVAILABLE : ", seats, SeatStatus.AVAILABLE);
        printList("BOOKED    : ", seats, SeatStatus.BOOKED);
        printList("BLOCKED   : ", seats, SeatStatus.BLOCKED);
        System.out.println(LINE);
        System.out.println();
        System.out.println("Seat Types:");
        System.out.println("A, F = Window");
        System.out.println("C, D = Aisle");
        System.out.println("B, E = Middle");
    }

    /** One column of the grid; the extra space after column C is the aisle. */
    private static String pad(String text, int column) {
        StringBuilder sb = new StringBuilder(text);
        while (sb.length() < CELL) {
            sb.append(' ');
        }
        if (column == 2) {
            sb.append(' ');
        }
        return sb.toString();
    }

    /** Prints the seats that have this status, PER_LINE seats per line. */
    private static void printList(String label, Map<String, SeatStatus> seats, SeatStatus status) {
        List<String> matching = new ArrayList<>();
        seats.forEach((seat, s) -> {
            if (s == status) {
                matching.add("[" + seat + "]");
            }
        });
        if (matching.isEmpty()) {
            System.out.println(label + "-");
            return;
        }
        for (int i = 0; i < matching.size(); i += PER_LINE) {
            String start = i == 0 ? label : " ".repeat(label.length());
            System.out.println(start + String.join(" ", matching.subList(i, Math.min(i + PER_LINE, matching.size()))));
        }
    }
}
