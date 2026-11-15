package com.smartstay.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Snapshot of the five bill steps for one reservation. */
public class Invoice {

    private int invoiceId;
    private final int nights;
    private final BigDecimal dailyRate;
    private final int extraGuests;
    private final BigDecimal baseCharge;        // step 1
    private final BigDecimal extraGuestCharge;  // step 2
    private final BigDecimal discount;          // step 3
    private final BigDecimal taxRate;
    private final BigDecimal tax;               // step 4
    private final BigDecimal advance;           // step 5
    private final BigDecimal finalAmount;       // negative = refund due to guest
    private final LocalDateTime generatedAt;

    public Invoice(int invoiceId, int nights, BigDecimal dailyRate, int extraGuests,
                          BigDecimal baseCharge, BigDecimal extraGuestCharge, BigDecimal discount,
                          BigDecimal taxRate, BigDecimal tax, BigDecimal advance,
                          BigDecimal finalAmount, LocalDateTime generatedAt) {
        this.invoiceId = invoiceId;
        this.nights = nights;
        this.dailyRate = dailyRate;
        this.extraGuests = extraGuests;
        this.baseCharge = baseCharge;
        this.extraGuestCharge = extraGuestCharge;
        this.discount = discount;
        this.taxRate = taxRate;
        this.tax = tax;
        this.advance = advance;
        this.finalAmount = finalAmount;
        this.generatedAt = generatedAt;
    }

    public int getInvoiceId() {
        return invoiceId;
    }

    public void setInvoiceId(int invoiceId) {
        this.invoiceId = invoiceId;
    }

    public int getNights() {
        return nights;
    }

    public BigDecimal getDailyRate() {
        return dailyRate;
    }

    public int getExtraGuests() {
        return extraGuests;
    }

    public BigDecimal getBaseCharge() {
        return baseCharge;
    }

    public BigDecimal getExtraGuestCharge() {
        return extraGuestCharge;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public BigDecimal getTax() {
        return tax;
    }

    public BigDecimal getAdvance() {
        return advance;
    }

    public BigDecimal getFinalAmount() {
        return finalAmount;
    }

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }

    /** Amount the tax is applied to: base + extra guests - discount. */
    public BigDecimal getSubtotal() {
        return baseCharge.add(extraGuestCharge).subtract(discount);
    }

    /** Full cost of the stay before the advance is deducted. */
    public BigDecimal getTotalBeforeAdvance() {
        return getSubtotal().add(tax);
    }

    /** True when the advance paid exceeds the bill (assumption A4). */
    public boolean isRefundDue() {
        return finalAmount.signum() < 0;
    }
}
