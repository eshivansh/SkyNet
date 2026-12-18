package com.skynet.model;

import com.skynet.enums.LoyaltyTier;

public class Passenger {
    private final String passengerId;
    private final String name;
    private double walletBalance;
    private double totalSpent;

    public Passenger(String passengerId, String name, double walletBalance, double totalSpent) {
        if (name == null || name.trim().isEmpty() || name.contains(",")) {
            throw new IllegalArgumentException("Name cannot be empty or contain a comma.");
        }
        if (walletBalance < 0 || totalSpent < 0) {
            throw new IllegalArgumentException("Amounts cannot be negative.");
        }
        this.passengerId = passengerId;
        this.name = name.trim();
        this.walletBalance = walletBalance;
        this.totalSpent = totalSpent;
    }

    // synchronized: booking-counter threads can change the same wallet
    public synchronized void pay(double amount) {
        walletBalance -= amount;
        totalSpent += amount;
    }

    public synchronized void refund(double amount) {
        walletBalance += amount;
        totalSpent = Math.max(0, totalSpent - amount);
    }

    public synchronized void topUp(double amount) {
        walletBalance += amount;
    }

    public synchronized double getWalletBalance() {
        return walletBalance;
    }

    public synchronized double getTotalSpent() {
        return totalSpent;
    }

    public LoyaltyTier getTier() {
        return LoyaltyTier.forSpend(getTotalSpent());
    }

    public String getPassengerId() {
        return passengerId;
    }

    public String getName() {
        return name;
    }

    @Override
    public String toString() {
        return passengerId + " " + name + " (" + getTier() + ")";
    }
}
