package com.smartstay.service;

import com.smartstay.TestData;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Booking rules, tested at a fixed "now" of 9 Nov 2026 10:00 (Sri Lanka time). */
class ReservationValidatorTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 9);

    private final ReservationValidator validator = validatorAt(TODAY.atTime(10, 0));
    private final Room room101 = TestData.room("101", TestData.DELUXE, RoomStatus.AVAILABLE);

    private static ReservationValidator validatorAt(LocalDateTime now) {
        return new ReservationValidator(Clock.fixed(now.atZone(ZONE).toInstant(), ZONE));
    }

    private static void assertRejected(Runnable check) {
        assertThrows(ValidationException.class, check::run);
    }

    // ---------- 2-day advance booking and date validation ----------

    @Test
    void checkInTwoDaysAheadIsAccepted() {
        assertDoesNotThrow(() -> validator.validateStayDates(TODAY.plusDays(2), TODAY.plusDays(3)));
    }

    @Test
    void checkInOneDayAheadIsRejected() {
        assertRejected(() -> validator.validateStayDates(TODAY.plusDays(1), TODAY.plusDays(3)));
    }

    @Test
    void checkInTodayOrInThePastIsRejected() {
        assertRejected(() -> validator.validateStayDates(TODAY, TODAY.plusDays(2)));
        assertRejected(() -> validator.validateStayDates(TODAY.minusDays(5), TODAY.plusDays(2)));
    }

    @Test
    void checkOutMustBeAfterCheckIn() {
        assertRejected(() -> validator.validateStayDates(TODAY.plusDays(5), TODAY.plusDays(5)));
        assertRejected(() -> validator.validateStayDates(TODAY.plusDays(5), TODAY.plusDays(4)));
    }

    @Test
    void missingDatesAreRejected() {
        assertRejected(() -> validator.validateStayDates(null, TODAY.plusDays(5)));
        assertRejected(() -> validator.validateStayDates(TODAY.plusDays(5), null));
    }

    // ---------- number of guests ----------

    @Test
    void guestCountMustBeBetweenOneAndMaxOccupancy() {
        assertDoesNotThrow(() -> validator.validateGuestCount(TestData.DELUXE, 1));
        assertDoesNotThrow(() -> validator.validateGuestCount(TestData.DELUXE, 4)); // max occupancy
        assertRejected(() -> validator.validateGuestCount(TestData.DELUXE, 5));
        assertRejected(() -> validator.validateGuestCount(TestData.DELUXE, 0));
    }

    // ---------- room availability status ----------

    @Test
    void onlyAvailableActiveRoomsCanBeReserved() {
        assertDoesNotThrow(() -> validator.validateRoomBookable(room101));
        assertRejected(() -> validator.validateRoomBookable(
                TestData.room("102", TestData.DELUXE, RoomStatus.RESERVED)));
        assertRejected(() -> validator.validateRoomBookable(
                TestData.room("103", TestData.DELUXE, RoomStatus.UNDER_MAINTENANCE)));
        Room removed = TestData.room("104", TestData.DELUXE, RoomStatus.AVAILABLE);
        removed.setActive(false);
        assertRejected(() -> validator.validateRoomBookable(removed));
    }

    // ---------- overlapping reservations (existing stay: 20 Nov -> 23 Nov) ----------

    private final List<Reservation> existing = List.of(TestData.confirmed(1001, room101,
            LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 23), 2));

    @Test
    void overlappingStaysAreRejected() {
        assertRejected(() -> validator.validateNoOverlap(d(20), d(23), existing, 0)); // identical
        assertRejected(() -> validator.validateNoOverlap(d(21), d(22), existing, 0)); // inside
        assertRejected(() -> validator.validateNoOverlap(d(18), d(21), existing, 0)); // overlaps start
        assertRejected(() -> validator.validateNoOverlap(d(22), d(25), existing, 0)); // overlaps end
        assertRejected(() -> validator.validateNoOverlap(d(19), d(25), existing, 0)); // surrounds
    }

    @Test
    void backToBackStaysAreAllowed() {
        assertDoesNotThrow(() -> validator.validateNoOverlap(d(23), d(25), existing, 0)); // check-in on check-out day
        assertDoesNotThrow(() -> validator.validateNoOverlap(d(17), d(20), existing, 0)); // check-out on check-in day
    }

    @Test
    void cancelledAndSelfReservationsAreIgnored() {
        Reservation cancelled = TestData.reservation(1002, TestData.guest(2, "Other Guest"),
                room101, d(20), d(23), 2, ReservationStatus.CANCELLED);
        assertDoesNotThrow(() -> validator.validateNoOverlap(d(20), d(23), List.of(cancelled), 0));
        assertDoesNotThrow(() -> validator.validateNoOverlap(d(21), d(24), existing, 1001)); // modifying #1001
    }

    // ---------- 24-hour modification / cancellation rule (check-in 14:00) ----------

    private final Reservation tomorrow = TestData.confirmed(1003, room101,
            TODAY.plusDays(1), TODAY.plusDays(3), 2);

    @Test
    void changeAllowedBeforeCutoff() {
        // check-in 10 Nov 14:00 -> cut-off 9 Nov 14:00
        assertDoesNotThrow(() -> validatorAt(TODAY.atTime(10, 0)).validateChangeAllowed(tomorrow));
        assertDoesNotThrow(() -> validatorAt(TODAY.atTime(13, 59)).validateChangeAllowed(tomorrow));
    }

    @Test
    void changeRejectedAtAndAfterCutoff() {
        assertRejected(() -> validatorAt(TODAY.atTime(14, 0)).validateChangeAllowed(tomorrow));
        assertRejected(() -> validatorAt(TODAY.atTime(20, 0)).validateChangeAllowed(tomorrow));
        assertRejected(() -> validator.validateChangeAllowed(
                TestData.confirmed(1004, room101, TODAY, TODAY.plusDays(2), 2))); // checks in today
    }

    @Test
    void cancelledReservationCannotBeChangedAgain() {
        Reservation cancelled = TestData.reservation(1005, TestData.guest(3, "Third Guest"),
                room101, d(25), d(27), 1, ReservationStatus.CANCELLED);
        assertRejected(() -> validator.validateChangeAllowed(cancelled));
    }

    private static LocalDate d(int dayOfNovember) {
        return LocalDate.of(2026, 11, dayOfNovember);
    }
}
