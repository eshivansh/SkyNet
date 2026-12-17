package com.skynet.concurrency;

import com.skynet.model.Flight;
import com.skynet.service.BookingAndGateService;

import java.util.List;

/**
 * Background thread that prints how full each flight is, again and again.
 * It is a daemon thread, so it never keeps the app open: when main() ends, the JVM stops it.
 */
public class FlightMonitoringDaemon extends Thread {
    private final BookingAndGateService service;
    private volatile int intervalMillis;   // volatile: changed by the menu thread, read by this thread
    private int reports = 0;

    public FlightMonitoringDaemon(BookingAndGateService service, int intervalMillis) {
        super("Flight-Monitor");
        this.service = service;
        this.intervalMillis = intervalMillis;
        setDaemon(true);                  // must be set before start()
        setPriority(Thread.MIN_PRIORITY); // a report is less important than serving the user
    }

    @Override
    public void run() {
        try {
            while (!isInterrupted()) {
                reports++;
                printReport();
                Thread.sleep(intervalMillis);
            }
        } catch (InterruptedException e) {
            // interrupt() from the menu ends the loop: this is how the thread is stopped
            System.out.println("  [" + getName() + "] interrupted, stopped after " + reports + " report(s).");
        }
    }

    private void printReport() {
        List<Flight> flights = service.getAllFlights();
        // build the whole report first and print it at once, so lines from other threads do not mix in
        StringBuilder report = new StringBuilder();
        report.append("\n  [" + getName() + " | report " + reports + "]\n");
        for (Flight flight : flights) {
            int free = flight.getAvailableSeats();
            String note = "OK";
            if (free == 0) {
                note = "FULL";
            } else if (free * 5 <= flight.getTotalSeats()) {
                note = "almost full";
            }
            report.append(String.format("    %-6s %2d of %2d seats free  %s%n",
                    flight.getFlightId(), free, flight.getTotalSeats(), note));
        }
        System.out.print(report);
    }

    public void setIntervalMillis(int intervalMillis) {
        this.intervalMillis = intervalMillis;
    }
}
