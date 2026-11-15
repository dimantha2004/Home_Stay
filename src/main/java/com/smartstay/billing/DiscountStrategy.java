package com.smartstay.billing;

import com.smartstay.config.BookingPolicy;

import java.math.BigDecimal;

/** Strategy pattern: a discount rule that can be swapped without changing the invoice calculator. */
public interface DiscountStrategy {

    /** Discount amount for the given base room charge (not yet rounded). */
    BigDecimal calculateDiscount(BigDecimal baseCharge);

    /** Human-readable description shown on the invoice. */
    String getDescription();

    /** Factory method: chooses the discount rule for a stay length. */
    static DiscountStrategy forNights(int nights) {
        if (nights >= BookingPolicy.LONG_STAY_MIN_NIGHTS) {
            return new LongStayDiscount(BookingPolicy.LONG_STAY_DISCOUNT_RATE);
        }
        return new NoDiscount();
    }
}
