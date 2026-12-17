package com.skynet.util;

import java.util.Collection;
import java.util.Iterator;

/** Small generic helpers, shown in Reports menu option 10. */
public final class CollectionUtils {
    private CollectionUtils() {
    }

    /**
     * Bounded type: T must be comparable to itself (or to a supertype), so compareTo() can be called.
     * Works for String, Ticket, Integer ... with no casts.
     */
    public static <T extends Comparable<? super T>> T maxOf(Collection<? extends T> items) {
        Iterator<? extends T> it = items.iterator();
        if (!it.hasNext()) {
            throw new IllegalArgumentException("Cannot find the maximum of an empty collection.");
        }
        T max = it.next();
        while (it.hasNext()) {
            T next = it.next();
            if (next.compareTo(max) > 0) {
                max = next;
            }
        }
        return max;
    }

    /** Upper-bounded wildcard: accepts a collection of Integer, Double or any other Number. */
    public static double sumOf(Collection<? extends Number> numbers) {
        double total = 0;
        for (Number n : numbers) {
            total += n.doubleValue();
        }
        return total;
    }

    /** Lower-bounded wildcard: copies T items into a collection of T or any supertype of T (e.g. Object). */
    public static <T> void copyInto(Collection<? extends T> source, Collection<? super T> target) {
        for (T item : source) {
            target.add(item);
        }
    }

    /** Unbounded wildcard: prints a collection of any type. */
    public static void printAll(String title, Collection<?> items) {
        System.out.println("   " + title + " (" + items.size() + "):");
        for (Object item : items) {
            System.out.println("     - " + item);
        }
    }
}
