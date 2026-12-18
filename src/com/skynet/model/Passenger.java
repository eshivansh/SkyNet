package com.skynet.model;

import com.skynet.enums.LoyaltyTier;

public class Passenger {
    private final String passengerId;
    private final String name;
    private double walletBalance;
    private double totalSpent;

    public static final String NAME_RULE = "Names start with a letter and use only letters, spaces, dots, apostrophes or hyphens (at most 40).";

    // used for account holders and for every traveller on a ticket
    public static boolean isValidName(String name) {
        return name != null && name.trim().length() <= 40 && name.trim().matches("[A-Za-z][A-Za-z .'-]*");
    }

    public Passenger(String passengerId, String name, double walletBalance, double totalSpent) {
        if (!isValidName(name)) {
            throw new IllegalArgumentException(NAME_RULE);
        }
        if (walletBalance < 0 || totalSpent < 0) {
            throw new IllegalArgumentException("Amounts cannot be negative.");
        }
        this.passengerId = passengerId;
        this.name = name.trim();
        this.walletBalance = walletBalance;
        this.totalSpent = totalSpent;
    }

    // synchronized: two threads must never change the same wallet at once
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
