package com.skynet.enums;

public enum FlightStatus {
    ON_TIME("On time"),
    DELAYED("Delayed"),
    BOARDING("Boarding"),
    DEPARTED("Departed"),
    LANDED("Landed"),
    CANCELLED("Cancelled");

    private final String label;

    FlightStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
