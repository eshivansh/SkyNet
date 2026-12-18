package com.skynet.concurrency;

import com.skynet.enums.FlightStatus;
import com.skynet.model.Flight;
import com.skynet.service.BookingAndGateService;
import com.skynet.ui.ConsoleInput;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

// airport departures board; a daemon thread redraws it while the main thread waits for Enter
public class FlightMonitoringDaemon extends Thread {
    public static final String BOARD_HEADER =
            "Flight  From        To          Departs (IST) Arrives  Delay   Seats  Status";
    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("dd MMM HH:mm");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss");
    private static final int ROWS = 10;

    private final BookingAndGateService service;
    private final int refreshMillis;

    public FlightMonitoringDaemon(BookingAndGateService service, int refreshMillis) {
        super("Flight-Board");
        this.service = service;
        this.refreshMillis = refreshMillis;
        setDaemon(true);
        setPriority(Thread.MIN_PRIORITY);
    }

    @Override
    public void run() {
        try {
            while (!isInterrupted()) {
                ConsoleInput.clearScreen();
                LocalDateTime now = LocalDateTime.now();
                List<Flight> next = service.getAllFlights().stream()
                        .filter(f -> f.getStatus(now) != FlightStatus.LANDED)
                        .limit(ROWS)
                        .collect(Collectors.toList());
                System.out.println("\n  " + ConsoleInput.bold("SKYNET DEPARTURES - next " + next.size() + " flights")
                        + "            " + now.format(CLOCK) + " IST");
                System.out.println("  " + BOARD_HEADER);
                next.forEach(f -> System.out.println("  " + boardLine(f, now)));
                System.out.println("\n  Refreshes every " + refreshMillis / 1000 + " s. Press Enter to stop.");
                Thread.sleep(refreshMillis);
            }
        } catch (InterruptedException e) {
            System.out.println("  Board stopped.");
        }
    }

    // one board row; colour is added after padding so the columns stay aligned
    public static String boardLine(Flight f, LocalDateTime now) {
        String delay = f.getDelayMinutes() > 0 ? "+" + f.getDelayMinutes() + "m" : "-";
        return String.format("%-6s  %-10s  %-10s  %-12s  %-7s  %-6s  %5s  %s", f.getFlightId(), f.getSource(),
                f.getDestination(), f.getActualDeparture().format(DAY_TIME), f.getArrival().format(TIME), delay,
                f.getAvailableSeats() + "/" + f.getTotalSeats(), statusText(f, now));
    }

    public static String statusText(Flight f, LocalDateTime now) {
        FlightStatus status = f.getStatus(now);
        String label = status.getLabel();
        if (status == FlightStatus.CANCELLED) {
            label = ConsoleInput.red(label);
        } else if (status == FlightStatus.DELAYED) {
            label = ConsoleInput.yellow(label);
        } else if (status == FlightStatus.BOARDING || status == FlightStatus.ON_TIME) {
            label = ConsoleInput.green(label);
        }
        return label;
    }
}
