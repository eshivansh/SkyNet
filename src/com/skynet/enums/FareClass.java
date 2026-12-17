package com.skynet.enums;

/**
 * Travel class of a ticket.
 * rank: who goes first on the standby list and at the gate (1 = first).
 * multiplier: how many times the flight's base fare this class costs.
 */
public enum FareClass {
    ECONOMY(3, 1.0),
    BUSINESS(2, 2.0),
    FIRST(1, 3.0);

    private final int rank;
    private final double multiplier;

    FareClass(int rank, double multiplier) {
        this.rank = rank;
        this.multiplier = multiplier;
    }

    public int getRank() {
        return rank;
    }

    public double getMultiplier() {
        return multiplier;
    }
}
