package com.skynet.model;

import com.skynet.enums.LoyaltyTier;

/** A registered passenger with a loyalty tier and a wallet that pays for tickets. */
public class Passenger {
    private final String passengerId;   // P101, P102, ...
    private final String name;
    private final LoyaltyTier tier;
    private double walletBalance;       // the only field that changes, so it is guarded by synchronized

    public Passenger(String passengerId, String name, LoyaltyTier tier, double walletBalance) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Passenger name cannot be empty.");
        }
        if (walletBalance < 0) {
            throw new IllegalArgumentException("Wallet balance cannot be negative.");
        }
        this.passengerId = passengerId;
        this.name = name.trim();
        this.tier = tier;
        this.walletBalance = walletBalance;
    }

    // synchronized: the booking-counter threads can pay from the same wallet at the same time

    /** Takes money out of the wallet (the caller checks the balance first). */
    public synchronized void debit(double amount) {
        walletBalance = walletBalance - amount;
    }

    /** Puts money into the wallet (top-up or refund). */
    public synchronized void credit(double amount) {
        walletBalance = walletBalance + amount;
    }

    public synchronized double getWalletBalance() {
        return walletBalance;
    }

    public String getPassengerId() {
        return passengerId;
    }

    public String getName() {
        return name;
    }

    public LoyaltyTier getTier() {
        return tier;
    }

    @Override
    public String toString() {
        return passengerId + " " + name + " (" + tier + ")";
    }
}
