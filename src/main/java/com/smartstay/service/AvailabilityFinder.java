package com.smartstay.service;

import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomType;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Room-availability search algorithm (guest function "search available rooms by room type and date"). */
public class AvailabilityFinder {

    /** Rooms of the requested type (null = any) that are bookable and free for the whole stay. */
    public List<Room> findAvailableRooms(List<Room> rooms, List<Reservation> reservations,
                                                RoomType roomType, LocalDate checkIn, LocalDate checkOut) {
        // Pass 1: rooms already occupied for at least one night of the requested stay
        Set<String> clashingRoomIds = new HashSet<>();
        for (Reservation reservation : reservations) {
            if (reservation.isActive() && reservation.overlaps(checkIn, checkOut)) {
                clashingRoomIds.add(reservation.getRoom().getRoomId());
            }
        }

        // Pass 2: bookable rooms of the requested type that are not clashing
        List<Room> available = new ArrayList<>();
        for (Room room : rooms) {
            boolean typeMatches = roomType == null || room.getRoomType().equals(roomType);
            if (typeMatches && room.isBookable() && !clashingRoomIds.contains(room.getRoomId())) {
                available.add(room);
            }
        }
        return available;
    }
}
