package com.smartstay;

import com.smartstay.billing.InvoiceCalculator;
import com.smartstay.config.DatabaseConnection;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.RoomType;
import com.smartstay.service.AuthService;
import com.smartstay.service.ReservationService;
import com.smartstay.service.RoomService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Read-only checks against the real MySQL database loaded with
 * database/schema.sql + sample-data.sql. Skipped (not failed) when MySQL is not running.
 */
class DatabaseIntegrationTest {

    @BeforeAll
    static void requireDatabase() {
        boolean reachable;
        try (Connection connection = DatabaseConnection.getInstance().getConnection()) {
            reachable = connection.isValid(3);
        } catch (Exception e) {
            reachable = false;
        }
        assumeTrue(reachable, "MySQL not reachable - integration tests skipped");
    }

    @Test
    void roomPackagesMatchTableOneOfTheBrief() {
        List<RoomType> types = new RoomService().findAllRoomTypes();
        assertEquals(List.of("Standard", "Deluxe", "Suite", "Family Suite"),
                types.stream().map(RoomType::getDisplayName).toList());
        assertEquals(new BigDecimal("18000.00"), types.get(3).getDailyRate());
        assertEquals(new BigDecimal("0.1200"), types.get(1).getTaxRate());
    }

    /** Cross-checks every stored seed invoice against the Java calculator. */
    @Test
    void storedInvoicesMatchCalculator() {
        InvoiceCalculator calculator = new InvoiceCalculator();
        List<Reservation> reservations = new ReservationService().findAll();
        assertTrue(reservations.size() >= 8);
        for (Reservation reservation : reservations) {
            Invoice stored = reservation.getInvoice();
            assertNotNull(stored, "invoice for #" + reservation.getBookingId());
            Invoice expected = calculator.calculate(reservation);
            String label = "booking #" + reservation.getBookingId();
            assertEquals(expected.getBaseCharge(), stored.getBaseCharge(), label);
            assertEquals(expected.getExtraGuestCharge(), stored.getExtraGuestCharge(), label);
            assertEquals(expected.getDiscount(), stored.getDiscount(), label);
            assertEquals(expected.getTax(), stored.getTax(), label);
            assertEquals(expected.getFinalAmount(), stored.getFinalAmount(), label);
        }
    }

    @Test
    void adminLoginAcceptsCorrectPasswordOnly() {
        AuthService auth = new AuthService();
        assertEquals("admin", auth.login("admin", "Admin@123").getUsername());
        assertThrows(ValidationException.class, () -> auth.login("admin", "wrong"));
        assertThrows(ValidationException.class, () -> auth.login("nobody", "Admin@123"));
    }
}
