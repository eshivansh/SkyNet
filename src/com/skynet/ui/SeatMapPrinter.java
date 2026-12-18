package com.skynet.ui;

import com.skynet.model.Flight;
import com.skynet.model.SeatLayout;
import org.jline.terminal.Attributes;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// the cabin seen from above: seat letters A-F run down, seat rows 1-10 run across, the aisle is between C and D
public final class SeatMapPrinter {
    private static final int LETTERS = SeatLayout.COLUMNS.length();

    private SeatMapPrinter() {
    }

    // group = seats already picked for earlier travellers in this booking; returns a free seat, or null for back
    public static String choose(Flight flight, Set<String> booked, Set<String> held, Set<String> group,
                                String firstFree, String who) {
        Set<String> taken = new HashSet<>(booked);
        taken.addAll(group);
        if (ConsoleInput.arrowKeys()) {
            try {
                return chooseWithKeys(flight, booked, held, group, taken, firstFree, who);
            } catch (IOException e) {
                System.out.println("  Arrow keys stopped working; type the seat instead.");
            }
        }
        System.out.print(render(flight, booked, held, group, null, who));
        List<String> seats = SeatLayout.seatsFor(flight.getTotalSeats());
        while (true) {
            String input = ConsoleInput.readText("  Seat, or W/M/A for first window/middle/aisle (0 = back)", firstFree);
            if (input.trim().equals("0")) {
                return null;
            }
            String seat = shortcut(input, seats, taken, held);
            if (seat == null && input.trim().matches("(?i)[wma]")) {
                System.out.println(ConsoleInput.red("  No free seat of that type. Pick another seat."));
                continue;
            }
            if (seat == null) {
                seat = SeatLayout.normalize(input);
            }
            String problem = problem(seat, seats, booked, held, group);
            if (problem == null) {
                return seat;
            }
            System.out.println(ConsoleInput.red("  " + problem));
        }
    }

    // seats are listed A1..F1, A2..F2, so Up/Down step one letter and Left/Right one row
    private static String chooseWithKeys(Flight flight, Set<String> booked, Set<String> held, Set<String> group,
                                         Set<String> taken, String firstFree, String who) throws IOException {
        List<String> seats = SeatLayout.seatsFor(flight.getTotalSeats());
        int cursor = Math.max(0, seats.indexOf(firstFree));
        String message = "";
        int drawn = 0;
        Attributes saved = ConsoleInput.rawMode();
        try {
            while (true) {
                String seat = seats.get(cursor);
                String map = render(flight, booked, held, group, seat, who)
                        + "  " + ConsoleInput.bold(seat + " - " + SeatLayout.typeOf(seat)) + "   "
                        + ConsoleInput.red(message) + "\n"
                        + ConsoleInput.dim("  Arrows move, Enter select, W/M/A first window/middle/aisle, Esc back") + "\n";
                drawn = ConsoleInput.redraw(drawn, map);

                message = "";
                ConsoleInput.Key key = ConsoleInput.readKey();
                if (key == ConsoleInput.Key.UP && cursor % LETTERS > 0) {
                    cursor--;
                } else if (key == ConsoleInput.Key.DOWN && cursor % LETTERS < LETTERS - 1 && cursor + 1 < seats.size()) {
                    cursor++;
                } else if (key == ConsoleInput.Key.LEFT && cursor - LETTERS >= 0) {
                    cursor -= LETTERS;
                } else if (key == ConsoleInput.Key.RIGHT && cursor + LETTERS < seats.size()) {
                    cursor += LETTERS;
                } else if (key == ConsoleInput.Key.BACK) {
                    return null;
                } else if (key == ConsoleInput.Key.ENTER) {
                    String problem = problem(seat, seats, booked, held, group);
                    if (problem == null) {
                        return seat;
                    }
                    message = problem;
                } else if (key == ConsoleInput.Key.OTHER) {
                    String jump = shortcut(String.valueOf((char) ConsoleInput.lastChar()), seats, taken, held);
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
    private static String shortcut(String input, List<String> seats, Set<String> taken, Set<String> held) {
        String type;
        switch (input.trim().toUpperCase()) {
            case "W": type = "Window"; break;
            case "M": type = "Middle"; break;
            case "A": type = "Aisle"; break;
            default: return null;
        }
        for (String seat : seats) {
            if (SeatLayout.typeOf(seat).equals(type) && !taken.contains(seat) && !held.contains(seat)) {
                return seat;
            }
        }
        return null;
    }

    private static String problem(String seat, List<String> seats, Set<String> booked, Set<String> held,
                                  Set<String> group) {
        if (!seats.contains(seat)) {
            return "There is no seat " + seat + " on this flight.";
        }
        if (booked.contains(seat)) {
            return seat + " is already booked.";
        }
        if (group.contains(seat)) {
            return seat + " is already chosen for someone in this booking.";
        }
        if (held.contains(seat)) {
            return seat + " is on hold for another passenger.";
        }
        return null;
    }

    // free seats show their name, booked XX, held for someone else HH, this booking's seats GR
    private static String render(Flight flight, Set<String> booked, Set<String> held, Set<String> group,
                                 String cursor, String who) {
        StringBuilder out = new StringBuilder();
        out.append("\n  ").append(ConsoleInput.bold(flight.getFlightId() + "  " + flight.getRoute()))
                .append("   seat for ").append(ConsoleInput.bold(who)).append("\n");
        int total = flight.getTotalSeats();
        int rows = SeatLayout.rowsFor(total);
        out.append("  FRONT ");
        for (int row = 1; row <= rows; row++) {
            out.append(String.format("%-6s", " " + row));
        }
        out.append("\n");
        for (int letter = 0; letter < LETTERS; letter++) {
            out.append("    ").append(SeatLayout.COLUMNS.charAt(letter)).append("   ");
            for (int row = 1; row <= rows; row++) {
                String seat = SeatLayout.seatAt(row, letter);
                String label = String.format("%-5s", "[" + seat + "]");
                String cell;
                if ((row - 1) * LETTERS + letter >= total) {
                    cell = "     ";
                } else if (seat.equals(cursor)) {
                    cell = ConsoleInput.inverse(label);
                } else if (booked.contains(seat)) {
                    cell = ConsoleInput.red(String.format("%-5s", "[XX]"));
                } else if (group.contains(seat)) {
                    cell = ConsoleInput.bold(String.format("%-5s", "[GR]"));
                } else if (held.contains(seat)) {
                    cell = ConsoleInput.yellow(String.format("%-5s", "[HH]"));
                } else {
                    cell = ConsoleInput.green(label);
                }
                out.append(cell).append(" ");
            }
            out.append("\n");
            if (letter == 2) {
                out.append("        ").append("-".repeat(rows * 6 - 1)).append("  aisle\n");
            }
        }
        int free = total - booked.size() - held.size() - group.size();
        out.append("\n  [A1] free  [XX] booked  [HH] on hold  [GR] this booking   ").append(free).append(" of ")
                .append(total).append(" free\n  A/F window   B/E middle   C/D aisle\n");
        return out.toString();
    }
}
