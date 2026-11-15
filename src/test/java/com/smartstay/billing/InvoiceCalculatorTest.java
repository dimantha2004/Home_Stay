package com.smartstay.billing;

import com.smartstay.TestData;
import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.RoomStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies the brief's 5-step bill calculation, including boundary cases. */
class InvoiceCalculatorTest {

    private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 1);

    private final InvoiceCalculator calculator = new InvoiceCalculator();

    private Invoice invoiceFor(String type, int nights, int guests) {
        Reservation reservation = TestData.confirmed(1,
                TestData.room("101", TestData.roomType(type), RoomStatus.AVAILABLE),
                CHECK_IN, CHECK_IN.plusDays(nights), guests);
        return calculator.calculate(reservation);
    }

    /** The first 8 rows are the seed invoices #1001-#1008 in sample-data.sql. */
    @ParameterizedTest(name = "{0}, {1} nights, {2} guests -> payable {7}")
    @CsvSource({
            // type,       nights, guests, base,     extra,    discount, tax,      final
            "STANDARD,      2, 2, 12000.00,     0.00,     0.00,  1200.00,   3200.00",
            "DELUXE,        6, 4, 54000.00, 18000.00,  6480.00,  7862.40,  63382.40",
            "SUITE,         2, 3, 28000.00,     0.00,     0.00,  4200.00,  22200.00",
            "FAMILY_SUITE,  5, 6, 90000.00, 25000.00, 10800.00, 15630.00, 109830.00",
            "STANDARD,      4, 1, 24000.00,     0.00,     0.00,  2400.00,  16400.00",
            "DELUXE,        4, 2, 36000.00,     0.00,     0.00,  4320.00,  30320.00",
            "STANDARD,      3, 2, 18000.00,     0.00,     0.00,  1800.00,   9800.00",
            "STANDARD,      1, 1,  6000.00,     0.00,     0.00,   600.00,  -3400.00",
            // boundaries: 4 nights (no discount) vs 5 nights (discount); capacity vs capacity+1
            "DELUXE,        4, 3, 36000.00,  6000.00,     0.00,  5040.00,  37040.00",
            "DELUXE,        5, 2, 45000.00,     0.00,  5400.00,  4752.00,  34352.00",
            "SUITE,         1, 3, 14000.00,     0.00,     0.00,  2100.00,   6100.00",
            "SUITE,         1, 4, 14000.00,  2000.00,     0.00,  2400.00,   8400.00"
    })
    void calculatesEveryStepInOrder(String type, int nights, int guests, String base, String extra,
                                    String discount, String tax, String finalAmount) {
        Invoice invoice = invoiceFor(type, nights, guests);

        assertEquals(nights, invoice.getNights());
        assertEquals(new BigDecimal(base), invoice.getBaseCharge(), "step 1 base charge");
        assertEquals(new BigDecimal(extra), invoice.getExtraGuestCharge(), "step 2 extra guests");
        assertEquals(new BigDecimal(discount), invoice.getDiscount(), "step 3 discount");
        assertEquals(new BigDecimal(tax), invoice.getTax(), "step 4 tax");
        assertEquals(new BigDecimal("10000.00"), invoice.getAdvance(), "step 5 advance");
        assertEquals(new BigDecimal(finalAmount), invoice.getFinalAmount(), "final payable");
    }

    @Test
    void totalsAreConsistent() {
        Invoice invoice = invoiceFor("DELUXE", 6, 4);
        assertEquals(new BigDecimal("65520.00"), invoice.getSubtotal());
        assertEquals(new BigDecimal("73382.40"), invoice.getTotalBeforeAdvance());
        assertEquals(invoice.getTotalBeforeAdvance().subtract(invoice.getAdvance()), invoice.getFinalAmount());
        assertEquals(2, invoice.getExtraGuests());
    }

    @Test
    void refundIsDueWhenAdvanceExceedsBill() {
        assertTrue(invoiceFor("STANDARD", 1, 1).isRefundDue());
        assertFalse(invoiceFor("STANDARD", 2, 2).isRefundDue());
    }

    @Test
    void discountStrategyFactoryUsesFiveNightThreshold() {
        assertInstanceOf(NoDiscount.class, DiscountStrategy.forNights(4));
        assertInstanceOf(LongStayDiscount.class, DiscountStrategy.forNights(5));
        assertEquals("Long-stay discount (12% of base charge)", DiscountStrategy.forNights(7).getDescription());
    }
}
