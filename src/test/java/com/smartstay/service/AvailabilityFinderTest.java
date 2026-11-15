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

/** Room availability search by type and date range. */
class AvailabilityFinderTest {

    private final AvailabilityFinder finder = new AvailabilityFinder();

    private final Room std101 = TestData.room("101", TestData.STANDARD, RoomStatus.AVAILABLE);
    private final Room std102 = TestData.room("102", TestData.STANDARD, RoomStatus.AVAILABLE);
    private final Room std103 = TestData.room("103", TestData.STANDARD, RoomStatus.UNDER_MAINTENANCE);
    private final Room std104 = removedRoom();
    private final Room dlx201 = TestData.room("201", TestData.DELUXE, RoomStatus.AVAILABLE);
    private final List<Room> rooms = List.of(std101, std102, std103, std104, dlx201);

    // 101 booked 20-23 Nov; 102 had a booking for the same dates but it was cancelled
    private final List<Reservation> reservations = List.of(
            TestData.confirmed(1001, std101, d(20), d(23), 2),
            TestData.reservation(1002, TestData.guest(2, "Other Guest"), std102, d(20), d(23), 2,
                    ReservationStatus.CANCELLED));

    private Room removedRoom() {
        Room room = TestData.room("104", TestData.STANDARD, RoomStatus.AVAILABLE);
        room.setActive(false);
        return room;
    }

    private List<String> availableIds(com.smartstay.model.RoomType type, LocalDate in, LocalDate out) {
        return finder.findAvailableRooms(rooms, reservations, type, in, out).stream()
                .map(Room::getRoomId).toList();
    }

    @Test
    void excludesClashingMaintenanceRemovedAndOtherTypes() {
        assertEquals(List.of("102"), availableIds(TestData.STANDARD, d(21), d(22)));
    }

    @Test
    void backToBackStayIsAvailable() {
        assertEquals(List.of("101", "102"), availableIds(TestData.STANDARD, d(23), d(25)));
    }

    @Test
    void nullTypeSearchesAllTypes() {
        assertEquals(List.of("102", "201"), availableIds(null, d(21), d(22)));
    }

    @Test
    void noRoomsOfTypeGivesEmptyResult() {
        assertEquals(List.of(), availableIds(TestData.SUITE, d(21), d(22)));
    }

    private static LocalDate d(int dayOfNovember) {
        return LocalDate.of(2026, 11, dayOfNovember);
    }
}
