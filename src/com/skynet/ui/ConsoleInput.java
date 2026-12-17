package com.skynet.ui;

import java.util.Scanner;

/** All keyboard input goes through here, so every prompt re-asks until the input is valid. */
public final class ConsoleInput {
    // one Scanner for the whole app; several Scanners on System.in would steal each other's input
    private static final Scanner scanner = new Scanner(System.in);

    private ConsoleInput() {
    }

    /** Reads a non-empty line, trimmed. */
    public static String readText(String prompt) {
        System.out.print(prompt);
        String text = scanner.nextLine().trim();
        while (text.isEmpty()) {
            System.out.print("  Cannot be empty. " + prompt);
            text = scanner.nextLine().trim();
        }
        return text;
    }

    public static int readInt(String prompt) {
        while (true) {
            try {
                return Integer.parseInt(readText(prompt));
            } catch (NumberFormatException e) {
                System.out.println("  Please enter a whole number.");
            }
        }
    }

    public static double readDouble(String prompt) {
        while (true) {
            try {
                return Double.parseDouble(readText(prompt));
            } catch (NumberFormatException e) {
                System.out.println("  Please enter a number.");
            }
        }
    }

    /**
     * Asks for a number from 1 to count and returns it 0-based, so it can index an array directly,
     * e.g. FareClass.values()[readOption(...)].
     */
    public static int readOption(String label, int count, String options) {
        while (true) {
            int value = readInt(label + " (" + options + "): ");
            if (value >= 1 && value <= count) {
                return value - 1;
            }
            System.out.println("  Choose 1 to " + count + ".");
        }
    }
}
