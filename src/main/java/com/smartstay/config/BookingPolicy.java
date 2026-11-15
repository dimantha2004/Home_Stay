package com.smartstay.config;

import java.math.BigDecimal;
import java.time.LocalTime;

/** Business constants taken from the coursework brief. */
public final class BookingPolicy {

    /** Refundable advance charged at the time of reservation (brief: LKR 10,000). */
    public static final BigDecimal BOOKING_ADVANCE = new BigDecimal("10000.00");

    /** Guests must book at least this many days before check-in. */
    public static final int MIN_DAYS_IN_ADVANCE = 2;

    /** No modification or cancellation within this many hours of check-in. */
    public static final int CHANGE_CUTOFF_HOURS = 24;

    /** Assumed standard check-in time used for the 24-hour rule (assumption A5). */
    public static final LocalTime CHECK_IN_TIME = LocalTime.of(14, 0);

    /** Stays of at least this many nights qualify for the long-stay discount. */
    public static final int LONG_STAY_MIN_NIGHTS = 5;

    /** Long-stay discount applied to the base room charge (12%). */
    public static final BigDecimal LONG_STAY_DISCOUNT_RATE = new BigDecimal("0.12");

    private BookingPolicy() {
        // constants only - not instantiable
    }
}
