package com.smartstay.billing;

import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.RoomType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/** Builds an invoice using the brief's "Final bill calculation" in its exact order. */
public class InvoiceCalculator {

    public Invoice calculate(Reservation reservation) {
        RoomType roomType = reservation.getRoom().getRoomType();
        int nights = reservation.getNights();
        BigDecimal nightCount = BigDecimal.valueOf(nights);

        // Step 1 - Base room charge = daily rate x number of nights
        BigDecimal baseCharge = money(roomType.getDailyRate().multiply(nightCount));

        // Step 2 - Extra guest charge for each guest above the room's base capacity,
        //          charged per night (assumption A2)
        int extraGuests = roomType.extraGuestsFor(reservation.getNumberOfGuests());
        BigDecimal extraGuestCharge = money(roomType.getExtraGuestCharge()
                .multiply(BigDecimal.valueOf(extraGuests))
                .multiply(nightCount));

        // Step 3 - Discount on the BASE charge only (12% if 5+ nights) - Strategy pattern
        DiscountStrategy discountStrategy = DiscountStrategy.forNights(nights);
        BigDecimal discount = money(discountStrategy.calculateDiscount(baseCharge));
        BigDecimal subtotal = baseCharge.add(extraGuestCharge).subtract(discount);

        // Step 4 - Tax at the room type's rate, applied to the subtotal
        BigDecimal tax = money(subtotal.multiply(roomType.getTaxRate()));
        BigDecimal totalBeforeAdvance = subtotal.add(tax);

        // Step 5 - Deduct the refundable booking advance (negative result = refund due)
        BigDecimal advance = reservation.getAdvancePaid();
        BigDecimal finalAmount = totalBeforeAdvance.subtract(advance);

        return new Invoice(0, nights, roomType.getDailyRate(), extraGuests,
                baseCharge, extraGuestCharge, discount, roomType.getTaxRate(), tax,
                advance, finalAmount, LocalDateTime.now());
    }

    /** Rounds a monetary amount to cents. */
    private BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
