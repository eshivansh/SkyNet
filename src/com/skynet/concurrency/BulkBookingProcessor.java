package com.skynet.concurrency;

import com.skynet.enums.FareClass;
import com.skynet.exception.FlightOverbookedException;
import com.skynet.exception.InsufficientWalletBalanceException;
import com.skynet.model.BookingRequest;
import com.skynet.model.Ticket;
import com.skynet.service.BookingAndGateService;
import com.skynet.ui.ConsoleInput;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

// bulk booking file: a reader thread (producer) queues rows, a pool of counters (consumers) books them
public class BulkBookingProcessor {
    private static final int QUEUE_CAPACITY = 3;
    private static final int COUNTERS = 2;

    private final BookingAndGateService service;
    private volatile int skipped;
    private final BoundedBuffer<BookingRequest> queue = new BoundedBuffer<>(QUEUE_CAPACITY);

    public BulkBookingProcessor(BookingAndGateService service) {
        this.service = service;
    }

    public void process(File file) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(COUNTERS);
        List<Future<int[]>> results = new ArrayList<>();
        for (int i = 1; i <= COUNTERS; i++) {
            results.add(pool.submit(new Counter(i)));
        }
        Thread reader = new Thread(() -> readFile(file), "File-Reader");
        reader.start();
        reader.join();

        int confirmed = 0;
        int standby = 0;
        int rejected = 0;
        for (Future<int[]> result : results) {
            try {
                int[] counts = result.get();
                confirmed += counts[0];
                standby += counts[1];
                rejected += counts[2];
            } catch (ExecutionException e) {
                System.out.println(ConsoleInput.red("  A counter failed: " + e.getCause().getMessage()));
            }
        }
        pool.shutdown();
        System.out.printf("%n  Done: %d confirmed, %d on standby, %d rejected, %d bad row(s) skipped.%n", confirmed,
                standby, rejected, skipped);
    }

    // producer: one request per valid row, then one STOP per counter
    private void readFile(File file) {
        try (BufferedReader in = new BufferedReader(new FileReader(file))) {
            String line = in.readLine();
            int row = 1;
            while ((line = in.readLine()) != null) {
                row++;
                String[] cols = line.split(",");
                try {
                    queue.put(new BookingRequest(cols[0].trim().toUpperCase(), cols[1].trim().toUpperCase(),
                            FareClass.valueOf(cols[2].trim().toUpperCase())));
                } catch (ArrayIndexOutOfBoundsException | IllegalArgumentException e) {
                    System.out.println(ConsoleInput.red("  Row " + row + " skipped (bad data): " + line));
                    skipped++;
                }
            }
        } catch (IOException e) {
            System.out.println(ConsoleInput.red("  Cannot read " + file.getPath() + ": " + e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            try {
                for (int i = 0; i < COUNTERS; i++) {
                    queue.put(BookingRequest.STOP);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // consumer: books requests until STOP; returns {confirmed, standby, rejected}
    private class Counter implements Callable<int[]> {
        private final int number;

        Counter(int number) {
            this.number = number;
        }

        @Override
        public int[] call() throws InterruptedException {
            Thread.currentThread().setName("Counter-" + number);
            int[] counts = new int[3];
            while (true) {
                BookingRequest request = queue.take();
                if (request.isStopSignal()) {
                    return counts;
                }
                String result;
                try {
                    Ticket t = service.bookTicket(request.getPassengerId(), request.getFlightId(), request.getFareClass());
                    result = t.getStatus() + " " + t.getTicketId() + (t.getSeat() == null ? "" : " seat " + t.getSeat());
                    counts[t.getSeat() == null ? 1 : 0]++;
                } catch (FlightOverbookedException | InsufficientWalletBalanceException
                         | IllegalArgumentException | IllegalStateException e) {
                    result = ConsoleInput.red("REJECTED: " + e.getMessage());
                    counts[2]++;
                }
                System.out.printf("  %-10s %s -> %s%n", Thread.currentThread().getName(), request, result);
            }
        }
    }
}
