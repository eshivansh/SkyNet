package com.skynet.enums;

// earned from total spend; rank 1 is served first, discount comes off every fare
public enum LoyaltyTier {
    VIP(1, 10, 100_000),
    PLATINUM(2, 7, 50_000),
    GOLD(3, 5, 20_000),
    SILVER(4, 0, 0);

    private final int rank;
    private final int discountPercent;
    private final double minSpend;

    LoyaltyTier(int rank, int discountPercent, double minSpend) {
        this.rank = rank;
        this.discountPercent = discountPercent;
        this.minSpend = minSpend;
    }

    public static LoyaltyTier forSpend(double totalSpent) {
        for (LoyaltyTier tier : values()) {
            if (totalSpent >= tier.minSpend) {
                return tier;
            }
        }
        return SILVER;
    }

    public int getRank() {
        return rank;
    }

    public int getDiscountPercent() {
        return discountPercent;
    }

    public double getMinSpend() {
        return minSpend;
    }
}
