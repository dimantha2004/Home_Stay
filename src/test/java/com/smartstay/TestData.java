package com.smartstay;

import com.smartstay.model.BedType;
import com.smartstay.model.Guest;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.model.RoomType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Test fixtures mirroring Table 1 of the brief and database/sample-data.sql. */
public final class TestData {

    public static final RoomType STANDARD = new RoomType("STANDARD", "Standard",
            new BigDecimal("6000.00"), false, new BigDecimal("1000.00"), new BigDecimal("0.1000"), 2, 4);
    public static final RoomType DELUXE = new RoomType("DELUXE", "Deluxe",
            new BigDecimal("9000.00"), true, new BigDecimal("1500.00"), new BigDecimal("0.1200"), 2, 4);
    public static final RoomType SUITE = new RoomType("SUITE", "Suite",
            new BigDecimal("14000.00"), true, new BigDecimal("2000.00"), new BigDecimal("0.1500"), 3, 5);
    public static final RoomType FAMILY_SUITE = new RoomType("FAMILY_SUITE", "Family Suite",
            new BigDecimal("18000.00"), true, new BigDecimal("2500.00"), new BigDecimal("0.1500"), 4, 6);

    private TestData() {
    }

    public static RoomType roomType(String code) {
        return switch (code) {
            case "STANDARD" -> STANDARD;
            case "DELUXE" -> DELUXE;
            case "SUITE" -> SUITE;
            case "FAMILY_SUITE" -> FAMILY_SUITE;
            default -> throw new IllegalArgumentException(code);
        };
    }

    public static Guest guest(int guestId, String fullName) {
        return new Guest(guestId, String.format("TEST%04d", guestId), fullName,
                "0771234567", "guest" + guestId + "@example.com");
    }

    public static Room room(String roomId, RoomType type, RoomStatus status) {
        return new Room(roomId, type, BedType.DOUBLE, status);
    }

    public static Reservation reservation(int bookingId, Guest guest, Room room,
                                                 LocalDate checkIn, LocalDate checkOut, int guests,
                                                 ReservationStatus status) {
        return new Reservation(bookingId, guest, room, checkIn, checkOut, guests,
                new BigDecimal("10000.00"), status, LocalDateTime.of(2026, 11, 1, 9, 0));
    }

    public static Reservation confirmed(int bookingId, Room room, LocalDate checkIn,
                                               LocalDate checkOut, int guests) {
        return reservation(bookingId, guest(1, "Test Guest"), room, checkIn, checkOut, guests,
                ReservationStatus.CONFIRMED);
    }
}
