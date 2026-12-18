package com.skynet.concurrency;

import java.util.LinkedList;
import java.util.Queue;

// fixed-size queue: put() waits while full, take() waits while empty (wait/notifyAll)
public class BoundedBuffer<T> {
    private final Queue<T> items = new LinkedList<>();
    private final int capacity;
    private int producerWaits = 0;
    private int consumerWaits = 0;

    public BoundedBuffer(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be greater than zero.");
        }
        this.capacity = capacity;
    }

    public synchronized void put(T item) throws InterruptedException {
        // while, not if: re-check after waking (guarded block)
        while (items.size() == capacity) {
            producerWaits++;
            System.out.printf("   %-16s queue FULL (%d/%d), waiting...%n",
                    Thread.currentThread().getName(), items.size(), capacity);
            wait();
        }
        items.add(item);
        notifyAll();
    }

    public synchronized T take() throws InterruptedException {
        while (items.isEmpty()) {
            consumerWaits++;
            System.out.printf("   %-16s queue EMPTY, waiting...%n", Thread.currentThread().getName());
            wait();
        }
        T item = items.poll();
        notifyAll();
        return item;
    }

    public synchronized int getProducerWaits() {
        return producerWaits;
    }

    public synchronized int getConsumerWaits() {
        return consumerWaits;
    }
}
