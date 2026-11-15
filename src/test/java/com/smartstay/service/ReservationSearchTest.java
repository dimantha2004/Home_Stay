package com.smartstay.service;

import com.smartstay.TestData;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** HashMap lookup, name search and binary search by check-in date. */
class ReservationSearchTest {

    private final Room room = TestData.room("101", TestData.STANDARD, RoomStatus.AVAILABLE);

    // deliberately unsorted input, with two reservations on 14 Nov
    private final ReservationSearch search = new ReservationSearch(List.of(
            make(1001, "Nimal Perera", 19),
            make(1009, "Chen Wei", 14),
            make(1003, "James Wilson", 9),
            make(1002, "Kavindi Silva", 14),
            make(1004, "Fathima Rizwan", 23)));

    private Reservation make(int bookingId, String guestName, int checkInDay) {
        LocalDate checkIn = LocalDate.of(2026, 11, checkInDay);
        return TestData.reservation(bookingId, TestData.guest(bookingId, guestName), room,
                checkIn, checkIn.plusDays(2), 1, ReservationStatus.CONFIRMED);
    }

    private static List<Integer> ids(List<Reservation> reservations) {
        return reservations.stream().map(Reservation::getBookingId).toList();
    }

    @Test
    void findsByBookingId() {
        assertEquals("Kavindi Silva", search.findByBookingId(1002).orElseThrow().getGuest().getFullName());
        assertTrue(search.findByBookingId(9999).isEmpty());
    }

    @Test
    void findsByPartialGuestNameIgnoringCase() {
        assertEquals(List.of(1001), ids(search.findByGuestName("pere")));
        assertEquals(List.of(1001), ids(search.findByGuestName("  NIMAL ")));
        // Wilson (9 Nov), Wei (14 Nov), Rizwan (23 Nov): results come back in check-in order
        assertEquals(List.of(1003, 1009, 1004), ids(search.findByGuestName("w")));
        assertTrue(search.findByGuestName("Nobody").isEmpty());
        assertTrue(search.findByGuestName("   ").isEmpty());
    }

    @Test
    void binarySearchFindsAllReservationsOnADate() {
        assertEquals(List.of(1002, 1009), ids(search.findByCheckInDate(LocalDate.of(2026, 11, 14))));
        assertEquals(List.of(1003), ids(search.findByCheckInDate(LocalDate.of(2026, 11, 9))));  // first element
        assertEquals(List.of(1004), ids(search.findByCheckInDate(LocalDate.of(2026, 11, 23)))); // last element
    }

    @Test
    void binarySearchReturnsEmptyForDatesWithNoCheckIns() {
        assertTrue(search.findByCheckInDate(LocalDate.of(2026, 11, 1)).isEmpty());  // before all
        assertTrue(search.findByCheckInDate(LocalDate.of(2026, 11, 15)).isEmpty()); // between
        assertTrue(search.findByCheckInDate(LocalDate.of(2026, 12, 31)).isEmpty()); // after all
        assertTrue(new ReservationSearch(List.of()).findByCheckInDate(LocalDate.of(2026, 11, 9)).isEmpty());
    }

    @Test
    void sortsByCheckInThenBookingId() {
        assertEquals(List.of(1003, 1002, 1009, 1001, 1004), ids(search.getSortedByCheckIn()));
        assertThrows(UnsupportedOperationException.class, () -> search.getSortedByCheckIn().clear());
    }
}
