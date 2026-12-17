package com.skynet.service;

import com.skynet.model.Ticket;

import java.util.Comparator;

/**
 * Orders tickets by priority, used for the standby list and the boarding order:
 * 1. loyalty tier (VIP first), 2. fare class (FIRST first), 3. booking order (earlier first).
 */
public class TicketPriorityComparator implements Comparator<Ticket> {
    @Override
    public int compare(Ticket a, Ticket b) {
        int byTier = Integer.compare(a.getPassenger().getTier().getRank(), b.getPassenger().getTier().getRank());
        if (byTier != 0) {
            return byTier;
        }
        int byClass = Integer.compare(a.getFareClass().getRank(), b.getFareClass().getRank());
        if (byClass != 0) {
            return byClass;
        }
        // same tier and class: the ticket's natural order (Comparable) decides, i.e. who booked first
        return a.compareTo(b);
    }
}
