package com.smartstay.billing;

import com.smartstay.config.BookingPolicy;

import java.math.BigDecimal;

/** Used for stays shorter than the long-stay threshold: no discount. */
public class NoDiscount implements DiscountStrategy {

    @Override
    public BigDecimal calculateDiscount(BigDecimal baseCharge) {
        return BigDecimal.ZERO;
    }

    @Override
    public String getDescription() {
        return "No discount (stay shorter than " + BookingPolicy.LONG_STAY_MIN_NIGHTS + " nights)";
    }
}
