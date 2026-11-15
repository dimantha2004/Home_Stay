package com.smartstay.billing;

import java.math.BigDecimal;

/** Percentage discount on the base room charge for long stays (12% in the brief). */
public class LongStayDiscount implements DiscountStrategy {

    private final BigDecimal rate;

    public LongStayDiscount(BigDecimal rate) {
        this.rate = rate;
    }

    @Override
    public BigDecimal calculateDiscount(BigDecimal baseCharge) {
        return baseCharge.multiply(rate);
    }

    @Override
    public String getDescription() {
        return "Long-stay discount (" + rate.movePointRight(2).stripTrailingZeros().toPlainString()
                + "% of base charge)";
    }
}
