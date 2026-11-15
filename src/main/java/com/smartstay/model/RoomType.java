package com.smartstay.model;

import java.math.BigDecimal;
import java.util.Objects;

/** A room package from Table 1 of the brief (Standard, Deluxe, Suite, Family Suite). */
public final class RoomType {

    private final String typeCode;
    private final String displayName;
    private final BigDecimal dailyRate;
    private final boolean complimentaryBreakfast;
    private final BigDecimal extraGuestCharge;   // per extra guest, per night
    private final BigDecimal taxRate;            // e.g. 0.12 for 12%
    private final int baseCapacity;              // guests included in the daily rate
    private final int maxOccupancy;              // absolute limit including extra guests

    public RoomType(String typeCode, String displayName, BigDecimal dailyRate,
                           boolean complimentaryBreakfast, BigDecimal extraGuestCharge,
                           BigDecimal taxRate, int baseCapacity, int maxOccupancy) {
        this.typeCode = typeCode;
        this.displayName = displayName;
        this.dailyRate = dailyRate;
        this.complimentaryBreakfast = complimentaryBreakfast;
        this.extraGuestCharge = extraGuestCharge;
        this.taxRate = taxRate;
        this.baseCapacity = baseCapacity;
        this.maxOccupancy = maxOccupancy;
    }

    public String getTypeCode() {
        return typeCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BigDecimal getDailyRate() {
        return dailyRate;
    }

    public boolean hasComplimentaryBreakfast() {
        return complimentaryBreakfast;
    }

    public BigDecimal getExtraGuestCharge() {
        return extraGuestCharge;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public int getBaseCapacity() {
        return baseCapacity;
    }

    public int getMaxOccupancy() {
        return maxOccupancy;
    }

    /** Number of guests above the base capacity (never negative). */
    public int extraGuestsFor(int numberOfGuests) {
        return Math.max(0, numberOfGuests - baseCapacity);
    }

    /** Two RoomType objects are the same package if their codes match. */
    @Override
    public boolean equals(Object other) {
        return other instanceof RoomType that && typeCode.equals(that.typeCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(typeCode);
    }

    /** Shown in ComboBoxes and tables. */
    @Override
    public String toString() {
        return displayName;
    }
}
