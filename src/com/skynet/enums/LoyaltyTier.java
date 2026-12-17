package com.skynet.enums;

/**
 * Frequent-flyer tier of a passenger. A lower rank means a higher priority:
 * VIP passengers are promoted from standby and board before SILVER passengers.
 */
public enum LoyaltyTier {
    VIP(1),
    PLATINUM(2),
    GOLD(3),
    SILVER(4);

    private final int rank;

    LoyaltyTier(int rank) {
        this.rank = rank;
    }

    public int getRank() {
        return rank;
    }
}
