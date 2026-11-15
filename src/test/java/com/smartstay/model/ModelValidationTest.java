package com.smartstay.model;

import com.smartstay.TestData;
import com.smartstay.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Encapsulation: entities reject invalid data at construction / in setters. */
class ModelValidationTest {

    @Test
    void validGuestIsNormalised() {
        Guest guest = new Guest(0, " 958765432v ", " Kavindi Silva ", "077-123 4567", "k@example.com");
        assertEquals("958765432V", guest.getNicPassport());
        assertEquals("Kavindi Silva", guest.getFullName());
        assertEquals("0771234567", guest.getContactNumber());
        assertEquals("Guest", guest.getRole());
    }

    @Test
    void guestRequiresEveryField() {
        assertThrows(ValidationException.class, () -> new Guest(0, "", "A B", "0771234567", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", " ", "0771234567", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "A B", null, "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "A B", "0771234567", ""));
    }

    @Test
    void guestRejectsMalformedValues() {
        assertThrows(ValidationException.class, () -> new Guest(0, "12", "A B", "0771234567", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "R2D2", "0771234567", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "A B", "phone", "a@b.com"));
        assertThrows(ValidationException.class, () -> new Guest(0, "N1234567", "A B", "0771234567", "not-an-email"));
    }

    @Test
    void roomValidatesIdAndRequiredFields() {
        Room room = new Room(" a-12 ", TestData.SUITE, BedType.KING, RoomStatus.AVAILABLE);
        assertEquals("A-12", room.getRoomId());
        assertEquals(TestData.SUITE.getDailyRate(), room.getDailyRate());
        assertThrows(ValidationException.class,
                () -> new Room("10 1", TestData.SUITE, BedType.KING, RoomStatus.AVAILABLE));
        assertThrows(ValidationException.class,
                () -> new Room("101", null, BedType.KING, RoomStatus.AVAILABLE));
        assertThrows(ValidationException.class, () -> room.setStatus(null));
    }

    @Test
    void reservationComputesNightsAndOverlap() {
        Room room = TestData.room("101", TestData.STANDARD, RoomStatus.AVAILABLE);
        Reservation stay = TestData.confirmed(1, room, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 6), 2);
        assertEquals(5, stay.getNights());
        assertTrue(stay.overlaps(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 8)));
        assertFalse(stay.overlaps(LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 8)));
        assertThrows(ValidationException.class, () -> stay.setNumberOfGuests(0));
        assertThrows(ValidationException.class,
                () -> stay.setStayDates(LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 6)));
    }

    @Test
    void roomTypeCountsExtraGuests() {
        assertEquals(0, TestData.FAMILY_SUITE.extraGuestsFor(4));
        assertEquals(2, TestData.FAMILY_SUITE.extraGuestsFor(6));
        assertEquals(0, TestData.STANDARD.extraGuestsFor(1));
    }
}
