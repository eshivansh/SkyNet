package com.skynet.ui;

import com.skynet.model.Flight;
import com.skynet.model.SeatLayout;
import org.jline.terminal.Attributes;

import java.io.IOException;
import java.util.List;
import java.util.Set;

// the cabin map; with arrow keys the user walks over seats, otherwise types a seat number
public final class SeatMapPrinter {

    private SeatMapPrinter() {
    }

    // returns the chosen free seat, or null for back
    public static String choose(Flight flight, Set<String> booked, Set<String> held, String firstFree, String who) {
        if (ConsoleInput.arrowKeys()) {
            try {
                return chooseWithKeys(flight, booked, held, firstFree, who);
            } catch (IOException e) {
                System.out.println("  Arrow keys stopped working; type the seat instead.");
            }
        }
        System.out.print(render(flight, booked, held, null, who));
        List<String> seats = SeatLayout.seatsFor(flight.getTotalSeats());
        while (true) {
            String input = ConsoleInput.readText("  Seat, or W/M/A for first window/middle/aisle (0 = back)", firstFree);
            String seat = shortcut(input, flight, booked, held);
            if (seat == null) {
                seat = SeatLayout.normalize(input);
            }
            String problem = problem(seat, seats, booked, held);
            if (seat.equals("0")) {
                return null;
            } else if (problem != null) {
                System.out.println(ConsoleInput.red("  " + problem));
            } else {
                return seat;
            }
        }
    }

    private static String chooseWithKeys(Flight flight, Set<String> booked, Set<String> held, String firstFree,
                                         String who)
            throws IOException {
        List<String> seats = SeatLayout.seatsFor(flight.getTotalSeats());
        int cursor = seats.indexOf(firstFree);
        int width = SeatLayout.COLUMNS.length();
        String message = "";
        int drawn = 0;
        Attributes saved = ConsoleInput.rawMode();
        try {
            while (true) {
                String seat = seats.get(cursor);
                String map = render(flight, booked, held, seat, who)
                        + "  " + ConsoleInput.bold(seat + " - " + SeatLayout.typeOf(seat)) + "   "
                        + ConsoleInput.red(message) + "\n"
                        + ConsoleInput.dim("  Arrows move, Enter select, W/M/A jump to window/middle/aisle, Esc back") + "\n";
                StringBuilder out = new StringBuilder();
                if (drawn > 0) {
                    out.append("\033[").append(drawn).append("F\033[J");
                }
                out.append(map);
                drawn = map.split("\n", -1).length - 1;
                System.out.print(out);
                System.out.flush();

                message = "";
                ConsoleInput.Key key = ConsoleInput.readKey();
                if (key == ConsoleInput.Key.UP && cursor - width >= 0) {
                    cursor -= width;
                } else if (key == ConsoleInput.Key.DOWN && cursor + width < seats.size()) {
                    cursor += width;
                } else if (key == ConsoleInput.Key.LEFT && cursor % width > 0) {
                    cursor--;
                } else if (key == ConsoleInput.Key.RIGHT && cursor % width < width - 1 && cursor + 1 < seats.size()) {
                    cursor++;
                } else if (key == ConsoleInput.Key.BACK) {
                    return null;
                } else if (key == ConsoleInput.Key.ENTER) {
                    String problem = problem(seat, seats, booked, held);
                    if (problem == null) {
                        return seat;
                    }
                    message = problem;
                } else if (key == ConsoleInput.Key.OTHER) {
                    String jump = shortcut(String.valueOf((char) ConsoleInput.lastChar()), flight, booked, held);
                    if (jump != null) {
                        cursor = seats.indexOf(jump);
                    }
                }
            }
        } finally {
            ConsoleInput.restore(saved);
        }
    }

    // W, M or A: the first free seat of that type
    private static String shortcut(String input, Flight flight, Set<String> booked, Set<String> held) {
        String type;
        switch (input.trim().toUpperCase()) {
            case "W": type = "Window"; break;
            case "M": type = "Middle"; break;
            case "A": type = "Aisle"; break;
            default: return null;
        }
        for (String seat : SeatLayout.seatsFor(flight.getTotalSeats())) {
            if (SeatLayout.typeOf(seat).equals(type) && !booked.contains(seat) && !held.contains(seat)) {
                return seat;
            }
        }
        return null;
    }

    private static String problem(String seat, List<String> seats, Set<String> booked, Set<String> held) {
        if (seat.equals("0")) {
            return null;
        }
        if (!seats.contains(seat)) {
            return "There is no seat " + seat + " on this flight.";
        }
        if (booked.contains(seat)) {
            return seat + " is already booked.";
        }
        if (held.contains(seat)) {
            return seat + " is on hold for another passenger.";
        }
        return null;
    }

    // free seats show their number, booked XX, held for someone else HH; the cursor seat is highlighted
    private static String render(Flight flight, Set<String> booked, Set<String> held, String cursor, String who) {
        StringBuilder out = new StringBuilder();
        out.append("\n  ").append(ConsoleInput.bold(flight.getFlightId() + "  " + flight.getRoute()))
                .append("   seat for ").append(ConsoleInput.bold(who)).append("      ( FRONT )\n");
        out.append("       ");
        for (int col = 0; col < SeatLayout.COLUMNS.length(); col++) {
            out.append(String.format("%-5s", " " + SeatLayout.COLUMNS.charAt(col))).append(col == 2 ? "  " : "");
        }
        out.append("\n");
        int total = flight.getTotalSeats();
        int free = 0;
        for (int row = 1; row <= SeatLayout.rowsFor(total); row++) {
            out.append(String.format("   %2d  ", row));
            for (int col = 0; col < SeatLayout.COLUMNS.length(); col++) {
                String seat = SeatLayout.seatAt(row, col);
                String label = String.format("%-5s", "[" + seat + "]");
                String cell;
                if ((row - 1) * SeatLayout.COLUMNS.length() + col >= total) {
                    cell = "     ";
                } else if (seat.equals(cursor)) {
                    cell = ConsoleInput.inverse(label);
                } else if (booked.contains(seat)) {
                    cell = ConsoleInput.red("[XX] ");
                } else if (held.contains(seat)) {
                    cell = ConsoleInput.yellow("[HH] ");
                } else {
                    cell = ConsoleInput.green(label);
                }
                if (!booked.contains(seat) && !held.contains(seat) && (row - 1) * SeatLayout.COLUMNS.length() + col < total) {
                    free++;
                }
                out.append(cell).append(col == 2 ? "  " : "");
            }
            out.append("\n");
        }
        out.append("\n  [A1] free   [XX] booked   [HH] on hold   ").append(free).append(" of ").append(total)
                .append(" free   A/F window  B/E middle  C/D aisle\n");
        return out.toString();
    }
}
