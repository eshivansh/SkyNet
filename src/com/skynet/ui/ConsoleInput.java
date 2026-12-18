package com.skynet.ui;

import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Attributes;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.NonBlockingReader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.function.Function;

// all keyboard input: arrow keys through JLine in a real terminal, typed numbers everywhere else
public final class ConsoleInput {
    public static final int PAGE_SIZE = 10;

    enum Key { UP, DOWN, LEFT, RIGHT, ENTER, BACK, OTHER }

    private static Terminal terminal;
    private static LineReader reader;
    private static Scanner scanner;
    private static int lastChar;

    static {
        if (System.console() != null) {
            try {
                Terminal t = TerminalBuilder.builder().system(true).dumb(true).build();
                if (t.getType().startsWith("dumb")) {
                    t.close();
                } else {
                    useTerminal(t);
                }
            } catch (IOException | RuntimeException | LinkageError e) {
                terminal = null;
            }
        }
    }

    private ConsoleInput() {
    }

    static void useTerminal(Terminal t) {
        terminal = t;
        reader = LineReaderBuilder.builder().terminal(t)
                .option(LineReader.Option.DISABLE_EVENT_EXPANSION, true).build(); // keep ! and backslash as typed
    }

    public static boolean arrowKeys() {
        return terminal != null;
    }

    // ---------- typed input ----------

    // JLine measures the prompt itself, so it gets plain text on one line (% is special there, %% prints one); colours and earlier lines go to System.out
    private static String readLine(String prompt) {
        return readLine(prompt, null);
    }

    // mask is shown instead of each typed letter; null shows the letters
    private static String readLine(String prompt, Character mask) {
        try {
            if (reader != null) {
                int lastBreak = prompt.lastIndexOf('\n');
                System.out.print(prompt.substring(0, lastBreak + 1));
                System.out.flush();
                return reader.readLine(plain(prompt.substring(lastBreak + 1)).replace("%", "%%"), mask);
            }
            System.out.flush();
            System.out.print(prompt);
            if (scanner == null) {
                scanner = new Scanner(System.in);
            }
            return scanner.nextLine();
        } catch (UserInterruptException | EndOfFileException | NoSuchElementException e) {
            System.out.println("\n  Goodbye!");
            System.exit(0);
            return "";
        }
    }

    public static String readText(String prompt) {
        String text = readLine(prompt).trim();
        while (text.isEmpty()) {
            text = readLine("  Cannot be empty. " + prompt).trim();
        }
        return text;
    }

    // shows * for each letter; call only when arrowKeys() is true, other consoles cannot hide typing
    public static String readPassword(String prompt) {
        return readLine(prompt, '*');
    }

    // Enter keeps the default
    public static String readText(String prompt, String defaultValue) {
        String text = readLine(prompt + " [" + defaultValue + "]: ").trim();
        return text.isEmpty() ? defaultValue : text;
    }

    public static int readInt(String prompt, int defaultValue) {
        while (true) {
            try {
                return Integer.parseInt(readText(prompt, String.valueOf(defaultValue)));
            } catch (NumberFormatException e) {
                System.out.println(red("  Please enter a whole number."));
            }
        }
    }

    public static double readDouble(String prompt, double defaultValue) {
        while (true) {
            try {
                String shown = defaultValue == Math.rint(defaultValue) ? String.valueOf((long) defaultValue)
                        : String.valueOf(defaultValue);
                double value = Double.parseDouble(readText(prompt, shown));
                if (Double.isFinite(value)) {
                    return value;
                }
                System.out.println(red("  Please enter a normal number."));
            } catch (NumberFormatException e) {
                System.out.println(red("  Please enter a number."));
            }
        }
    }

    // Enter means yes
    public static boolean confirm(String prompt) {
        while (true) {
            String answer = readText(prompt + " (Y/N)", "Y").toLowerCase();
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no")) {
                return false;
            }
            System.out.println(red("  Please answer Y or N."));
        }
    }

    // ---------- lists: arrow keys or numbers, 10 per page ----------

    // menu of fixed options; returns 1..n, or 0 for back
    public static int menu(String title, String backLabel, List<String> options) {
        return choose(title, null, options, backLabel, true) + 1;
    }

    // returns the chosen item, or null for back
    public static <T> T pick(String title, String header, List<T> items, Function<T, String> label) {
        if (items.isEmpty()) {
            System.out.println("  " + title + ": nothing to show.");
            return null;
        }
        int index = choose(title, header, labels(items, label), "Back", true);
        return index < 0 ? null : items.get(index);
    }

    // read-only table with pages
    public static <T> void showPaged(String title, String header, List<T> items, Function<T, String> label) {
        if (items.isEmpty()) {
            System.out.println("  " + title + ": nothing to show.");
            return;
        }
        List<String> lines = labels(items, label);
        if (lines.size() <= PAGE_SIZE) {
            System.out.println("\n  " + bold(title));
            if (header != null) {
                System.out.println("  " + header);
            }
            lines.forEach(line -> System.out.println("  " + line));
            return;
        }
        choose(title, header, lines, "Done", false);
    }

    private static <T> List<String> labels(List<T> items, Function<T, String> label) {
        List<String> lines = new ArrayList<>();
        for (T item : items) {
            lines.add(label.apply(item));
        }
        return lines;
    }

    private static int choose(String title, String header, List<String> lines, String backLabel, boolean select) {
        if (terminal != null) {
            try {
                return chooseWithKeys(title, header, lines, backLabel, select);
            } catch (IOException e) {
                terminal = null;
                reader = null;
            }
        }
        return chooseWithNumbers(title, header, lines, backLabel, select);
    }

    private static int pages(int count) {
        return (count + PAGE_SIZE - 1) / PAGE_SIZE;
    }

    static String plain(String text) {
        return text.replaceAll("\033\\[[0-9;]*[A-Za-z]", "");
    }

    // screen rows a block takes, counting lines that wrap in a narrow window
    static int screenRows(String block) {
        int width = Math.max(20, terminal.getWidth() > 0 ? terminal.getWidth() : 120);
        int rows = 0;
        for (String line : block.split("\n", -1)) {
            rows += Math.max(1, (plain(line).length() + width - 1) / width);
        }
        return rows - 1;
    }

    // moves back over the last drawn block and clears it, then prints the new one
    static int redraw(int drawnRows, String block) {
        StringBuilder out = new StringBuilder();
        if (drawnRows > 0) {
            out.append("\033[").append(drawnRows).append("F\033[J");
        }
        out.append(block);
        System.out.print(out);
        System.out.flush();
        return screenRows(block);
    }

    private static int chooseWithNumbers(String title, String header, List<String> lines, String backLabel,
                                         boolean select) {
        int page = 0;
        while (true) {
            System.out.println("\n  " + bold(title));
            if (header != null) {
                System.out.println((select ? "      " : "  ") + header);
            }
            int start = page * PAGE_SIZE;
            for (int i = start; i < Math.min(start + PAGE_SIZE, lines.size()); i++) {
                System.out.println(select ? String.format("  %2d) %s", i + 1, lines.get(i)) : "  " + lines.get(i));
            }
            String pageText = pages(lines.size()) > 1
                    ? "  Page " + (page + 1) + "/" + pages(lines.size()) + ":  n = next  p = previous" : "";
            if (select) {
                System.out.println(pageText + "   0) " + backLabel);
            } else if (!pageText.isEmpty()) {
                System.out.println(pageText + "   Enter = " + backLabel);
            }
            if (!select && pageText.isEmpty()) {
                return -1;
            }
            String input = readLine(select ? "  Choose: " : "  > ").trim().toLowerCase();
            if (input.equals("n") && page < pages(lines.size()) - 1) {
                page++;
            } else if (input.equals("p") && page > 0) {
                page--;
            } else if (!select && !input.equals("n") && !input.equals("p")) {
                return -1;
            } else if (select && input.matches("\\d+")) {
                int number = Integer.parseInt(input);
                if (number == 0) {
                    return -1;
                }
                if (number <= lines.size()) {
                    return number - 1;
                }
                System.out.println(red("  Choose 0 to " + lines.size() + "."));
            } else if (select) {
                System.out.println(red("  Type a number from the list" + (pageText.isEmpty() ? "." : ", n or p.")));
            }
        }
    }

    // redraws the list in place; the highlighted row moves with the arrow keys
    private static int chooseWithKeys(String title, String header, List<String> lines, String backLabel,
                                      boolean select) throws IOException {
        int cursor = 0;
        String typed = "";
        int drawn = 0;
        String shown = "";
        boolean finished = false;
        Attributes saved = terminal.enterRawMode();
        try {
            while (true) {
                int page = cursor / PAGE_SIZE;
                List<String> block = new ArrayList<>();
                block.add("");
                block.add("  " + bold(title));
                if (header != null) {
                    block.add((select ? "        " : "  ") + header);
                }
                int start = page * PAGE_SIZE;
                for (int i = start; i < Math.min(start + PAGE_SIZE, lines.size()); i++) {
                    String row = select ? String.format("%2d) %s", i + 1, lines.get(i)) : lines.get(i);
                    block.add(select && i == cursor ? "  " + inverse("> " + row) : (select ? "    " : "  ") + row);
                }
                String pageText = pages(lines.size()) > 1 ? "Page " + (page + 1) + "/" + pages(lines.size())
                        + " (Left/Right or n/p)   " : "";
                block.add(dim("  " + pageText + (select ? "Up/Down move, Enter select, Esc " + backLabel.toLowerCase()
                        + ", or type a number" : "Enter or Esc = " + backLabel.toLowerCase()))
                        + (typed.isEmpty() ? "" : "   Number: " + typed));
                String text = String.join("\n", block) + "\n";
                if (!text.equals(shown)) {
                    drawn = redraw(drawn, text);
                    shown = text;
                }
                if (finished) {
                    return cursor;
                }

                Key key = readKey();
                int lastPage = pages(lines.size()) - 1;
                if (key == Key.OTHER && Character.isDigit(lastChar) && select) {
                    typed = typed + (char) lastChar;
                    if (typed.equals("0")) {
                        return -1;
                    }
                    int number = Integer.parseInt(typed);
                    if (number >= 1 && number <= lines.size()) {
                        cursor = number - 1;
                        // no longer number can follow, so take it now (after showing the highlight on it)
                        finished = number * 10 > lines.size();
                    } else {
                        typed = String.valueOf((char) lastChar);
                        int single = lastChar - '0';
                        if (single >= 1 && single <= lines.size()) {
                            cursor = single - 1;
                            finished = single * 10 > lines.size();
                        }
                    }
                    continue;
                }
                typed = "";
                if (key == Key.UP && select) {
                    cursor = Math.max(0, cursor - 1);
                } else if (key == Key.DOWN && select) {
                    cursor = Math.min(lines.size() - 1, cursor + 1);
                } else if ((key == Key.RIGHT || lastChar == 'n') && page < lastPage) {
                    cursor = Math.min(lines.size() - 1, (page + 1) * PAGE_SIZE);
                } else if ((key == Key.LEFT || lastChar == 'p') && page > 0) {
                    cursor = (page - 1) * PAGE_SIZE;
                } else if (key == Key.ENTER) {
                    return select ? cursor : -1;
                } else if (key == Key.BACK || lastChar == 'q') {
                    return -1;
                }
            }
        } finally {
            terminal.setAttributes(saved);
        }
    }

    // reads one key in raw mode; arrows arrive as ESC [ A..D (or ESC O A..D)
    static Key readKey() throws IOException {
        NonBlockingReader in = terminal.reader();
        lastChar = 0;
        int c = in.read();
        if (c < 0) {
            return Key.BACK;
        }
        if (c == 27) {
            int next = in.read(60);
            if (next != '[' && next != 'O') {
                return Key.BACK;
            }
            switch (in.read(60)) {
                case 'A': return Key.UP;
                case 'B': return Key.DOWN;
                case 'C': return Key.RIGHT;
                case 'D': return Key.LEFT;
                default: return Key.OTHER;
            }
        }
        if (c == 13 || c == 10) {
            return Key.ENTER;
        }
        if (c == 8 || c == 127) {
            return Key.BACK;
        }
        lastChar = Character.toLowerCase(c);
        return Key.OTHER;
    }

    static int lastChar() {
        return lastChar;
    }

    static Attributes rawMode() {
        return terminal.enterRawMode();
    }

    static void restore(Attributes saved) {
        terminal.setAttributes(saved);
    }

    // ---------- screen ----------

    public static String red(String text) {
        return paint(text, "31");
    }

    public static String green(String text) {
        return paint(text, "32");
    }

    public static String yellow(String text) {
        return paint(text, "33");
    }

    public static String bold(String text) {
        return paint(text, "1");
    }

    static String dim(String text) {
        return paint(text, "2");
    }

    static String inverse(String text) {
        return paint(text, "7");
    }

    // colour codes only in a real terminal; IDE consoles and piped output get plain text
    private static String paint(String text, String code) {
        return terminal == null ? text : "\033[" + code + "m" + text + "\033[0m";
    }

    public static void clearScreen() {
        if (terminal != null) {
            System.out.print("\033[H\033[2J");
            System.out.flush();
        }
    }

    // clears the screen and prints a boxed title
    public static void header(String title) {
        clearScreen();
        String line = "=".repeat(Math.max(60, title.length() + 4));
        System.out.println("\n  " + line);
        System.out.println("    " + bold(title));
        System.out.println("  " + line);
    }

    public static void pause() {
        if (terminal != null) {
            readLine("\n" + dim("  Press Enter to continue..."));
        }
    }

    // blocks until the user presses Enter (stops the live board)
    public static void waitForEnter() {
        readLine("");
    }
}
