package com.smartstay.model;

/** Lifecycle of a reservation. Cancelled reservations no longer block their dates. */
public enum ReservationStatus {
    CONFIRMED("Confirmed"),
    CANCELLED("Cancelled");

    private final String label;

    ReservationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
