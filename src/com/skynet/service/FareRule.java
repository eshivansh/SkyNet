package com.skynet.service;

/**
 * A custom functional interface: one step that changes a fare (a discount, a tax, ...).
 * Because it has a single abstract method, a lambda such as {@code fare -> fare * 0.9} is a FareRule.
 */
@FunctionalInterface
public interface FareRule {
    double apply(double fare);

    /** Joins two rules: first this one, then {@code next} on the result. */
    default FareRule andThen(FareRule next) {
        return fare -> next.apply(apply(fare));
    }

    /** A rule that leaves the fare as it is; the starting value when combining rules with reduce(). */
    static FareRule noChange() {
        return fare -> fare;
    }
}
