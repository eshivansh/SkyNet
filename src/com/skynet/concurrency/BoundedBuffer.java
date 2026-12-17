package com.skynet.concurrency;

import java.util.LinkedList;
import java.util.Queue;

/**
 * A fixed-size queue shared by producer threads (travel agents) and consumer threads
 * (booking counters). put() waits while the queue is full, take() waits while it is empty.
 * Both methods are synchronized, so wait() and notifyAll() are called while holding the lock.
 */
public class BoundedBuffer<T> {
    private final Queue<T> items = new LinkedList<>();
    private final int capacity;
    private int producerWaits = 0;   // how often an agent found the queue full
    private int consumerWaits = 0;   // how often a counter found the queue empty

    public BoundedBuffer(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be greater than zero.");
        }
        this.capacity = capacity;
    }

    /** Called by a producer. Blocks while the queue is full. */
    public synchronized void put(T item) throws InterruptedException {
        // a while loop, not an if: after waking up the queue may be full again (guarded block)
        while (items.size() == capacity) {
            producerWaits++;
            System.out.printf("   %-16s queue FULL (%d/%d), waiting...%n",
                    Thread.currentThread().getName(), items.size(), capacity);
            wait();   // releases the lock until another thread calls notifyAll()
        }
        items.add(item);
        notifyAll();  // wake up counters waiting for work
    }

    /** Called by a consumer. Blocks while the queue is empty. */
    public synchronized T take() throws InterruptedException {
        while (items.isEmpty()) {
            consumerWaits++;
            System.out.printf("   %-16s queue EMPTY, waiting...%n", Thread.currentThread().getName());
            wait();
        }
        T item = items.poll();
        notifyAll();  // wake up agents waiting for space
        return item;
    }

    public synchronized int getProducerWaits() {
        return producerWaits;
    }

    public synchronized int getConsumerWaits() {
        return consumerWaits;
    }
}
