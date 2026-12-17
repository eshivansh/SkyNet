package com.skynet.concurrency;

import com.skynet.enums.FareClass;
import com.skynet.enums.TicketStatus;
import com.skynet.exception.FlightOverbookedException;
import com.skynet.exception.InsufficientWalletBalanceException;
import com.skynet.model.BookingRequest;
import com.skynet.model.Flight;
import com.skynet.model.Passenger;
import com.skynet.model.Ticket;
import com.skynet.service.BookingAndGateService;

import java.util.ArrayList;
import java.util.List;

/**
 * Producer-consumer demo. Travel agents (producers) put booking requests into a small shared queue;
 * booking counters (consumers) take them out and book real tickets on a new flight. The counters
 * are slower, so the agents often find the queue full and have to wait.
 */
public class BookingCounterSimulation {
    // a small queue and slow counters make the waiting easy to see
    private static final int QUEUE_CAPACITY = 3;
    private static final int AGENTS = 2;
    private static final int COUNTERS = 2;
    private static final int SIM_SEATS = 6;
    private static final int AGENT_DELAY_MILLIS = 30;
    private static final int COUNTER_DELAY_MILLIS = 120;

    /** Producer: puts its requests into the queue one by one. */
    static class TravelAgent implements Runnable {
        private final BoundedBuffer<BookingRequest> queue;
        private final List<BookingRequest> requests;

        TravelAgent(BoundedBuffer<BookingRequest> queue, List<BookingRequest> requests) {
            this.queue = queue;
            this.requests = requests;
        }

        @Override
        public void run() {
            try {
                for (BookingRequest request : requests) {
                    queue.put(request);
                    System.out.printf("   %-16s queued   %s%n", Thread.currentThread().getName(), request);
                    Thread.sleep(AGENT_DELAY_MILLIS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Consumer: takes requests until it gets STOP, and books each one. */
    static class BookingCounter implements Runnable {
        private final BoundedBuffer<BookingRequest> queue;
        private final BookingAndGateService service;
        // only this counter's thread changes these; they are read after join()
        private int confirmed = 0;
        private int standby = 0;
        private int rejected = 0;

        BookingCounter(BoundedBuffer<BookingRequest> queue, BookingAndGateService service) {
            this.queue = queue;
            this.service = service;
        }

        @Override
        public void run() {
            try {
                while (true) {
                    BookingRequest request = queue.take();
                    if (request.isStopSignal()) {
                        System.out.printf("   %-16s got STOP, closing the counter.%n", Thread.currentThread().getName());
                        break;
                    }
                    System.out.printf("   %-16s %s -> %s%n", Thread.currentThread().getName(), request, process(request));
                    Thread.sleep(COUNTER_DELAY_MILLIS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        private String process(BookingRequest request) {
            try {
                Ticket ticket = service.bookTicket(request.getPassengerId(), request.getFlightId(),
                        request.getFareClass());
                if (ticket.getStatus() == TicketStatus.CONFIRMED) {
                    confirmed++;
                } else {
                    standby++;
                }
                return ticket.getStatus() + " " + ticket.getTicketId();
            } catch (FlightOverbookedException | InsufficientWalletBalanceException e) {
                rejected++;
                return "REJECTED (" + e.getMessage() + ")";
            } catch (IllegalArgumentException | IllegalStateException e) {
                rejected++;
                return "REJECTED (" + e.getMessage() + ")";
            }
        }
    }

    /** SN901, or the next free number if that flight exists from an earlier run. */
    private static String nextFreeFlightId(BookingAndGateService service) {
        int number = 901;
        while (service.findFlight("SN" + number) != null) {
            number++;
        }
        return "SN" + number;
    }

    /** Creates the flight, starts the threads, waits for all of them, then prints the totals. */
    public static void runSimulation(BookingAndGateService service) throws InterruptedException {
        Flight flight = service.addFlight(nextFreeFlightId(service),
                "Delhi", "Goa", SIM_SEATS, 3000);
        List<Passenger> passengers = service.getAllPassengers();
        BoundedBuffer<BookingRequest> queue = new BoundedBuffer<>(QUEUE_CAPACITY);

        System.out.println("\n===== BOOKING COUNTERS =====");
        System.out.println("   Flight " + flight + " with " + SIM_SEATS + " seats. " + AGENTS
                + " travel agents put requests into a queue of size " + QUEUE_CAPACITY + ".");
        System.out.println("   " + COUNTERS + " booking counters take requests out. Counters are slower,"
                + " so agents must wait when the queue is full.\n");

        List<List<BookingRequest>> work = new ArrayList<>();
        for (int i = 0; i < AGENTS; i++) {
            work.add(new ArrayList<>());
        }
        FareClass[] classes = FareClass.values();
        // deal the passengers out to the agents in turn, with a mix of classes
        for (int i = 0; i < passengers.size(); i++) {
            work.get(i % AGENTS).add(new BookingRequest(passengers.get(i).getPassengerId(), flight.getFlightId(),
                    classes[i % classes.length]));
        }

        List<BookingCounter> counters = new ArrayList<>();
        List<Thread> counterThreads = new ArrayList<>();
        for (int i = 1; i <= COUNTERS; i++) {
            BookingCounter counter = new BookingCounter(queue, service);
            counters.add(counter);
            counterThreads.add(new Thread(counter, "Counter-" + i));
        }
        List<Thread> agentThreads = new ArrayList<>();
        for (int i = 0; i < AGENTS; i++) {
            agentThreads.add(new Thread(new TravelAgent(queue, work.get(i)), "Agent-" + (i + 1)));
        }

        // the counters start first and wait on the empty queue
        for (Thread t : counterThreads) {
            t.start();
        }
        Thread.sleep(100);
        for (Thread t : agentThreads) {
            t.start();
        }
        // wait until every agent has queued all its requests
        for (Thread t : agentThreads) {
            t.join();
        }
        // one STOP per counter, so each counter thread finishes
        for (int i = 0; i < COUNTERS; i++) {
            queue.put(BookingRequest.STOP);
        }
        for (Thread t : counterThreads) {
            t.join();
        }

        int confirmed = 0;
        int standby = 0;
        int rejected = 0;
        for (BookingCounter counter : counters) {
            confirmed += counter.confirmed;
            standby += counter.standby;
            rejected += counter.rejected;
        }
        System.out.println("\n   Requests: " + passengers.size() + " | confirmed: " + confirmed + " | standby: "
                + standby + " | rejected: " + rejected);
        System.out.println("   Agents waited on a FULL queue " + queue.getProducerWaits()
                + " time(s); counters waited on an EMPTY queue " + queue.getConsumerWaits() + " time(s).");
        System.out.println("   Free seats on " + flight.getFlightId() + ": " + flight.getAvailableSeats()
                + ". Every request was handled exactly once.");
    }
}
