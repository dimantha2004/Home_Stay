package com.smartstay.service;

import com.smartstay.config.DatabaseConnection;
import com.smartstay.dao.ReservationDao;
import com.smartstay.dao.RoomDao;
import com.smartstay.dao.RoomTypeDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.BedType;
import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.model.RoomType;

import java.sql.SQLIntegrityConstraintViolationException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Administrator room management: add, update, remove, change status, view and filter. */
public class RoomService {

    private final RoomDao roomDao = new RoomDao();
    private final RoomTypeDao roomTypeDao = new RoomTypeDao();
    private final ReservationDao reservationDao = new ReservationDao();
    private final DatabaseConnection database = DatabaseConnection.getInstance();

    public List<RoomType> findAllRoomTypes() {
        return roomTypeDao.findAll();
    }

    /** All rooms that have not been removed. */
    public List<Room> findAllRooms() {
        return roomDao.findAllActive();
    }

    public Room addRoom(String roomId, RoomType roomType, BedType bedType,
                               RoomStatus status) {
        Room room = new Room(roomId, roomType, bedType, status); // validates input
        database.inTransaction(connection -> {
            try {
                roomDao.insert(connection, room);
                return null;
            } catch (SQLIntegrityConstraintViolationException duplicate) {
                // the ID may belong to a previously removed room, which is kept for history
                throw new ValidationException("Room ID " + room.getRoomId()
                        + " is already in use (including previously removed rooms).");
            }
        });
        return room;
    }

    public void updateRoom(Room room) {
        int changed = database.inTransaction(connection -> roomDao.update(connection, room));
        if (changed == 0) {
            throw new ValidationException("Room " + room.getRoomId() + " no longer exists.");
        }
    }

    public void changeStatus(String roomId, RoomStatus status) {
        if (status == null) {
            throw new ValidationException("Please select an availability status.");
        }
        int changed = database.inTransaction(connection -> roomDao.updateStatus(connection, roomId, status));
        if (changed == 0) {
            throw new ValidationException("Room " + roomId + " no longer exists.");
        }
    }

    /** Safe removal: refused while the room still has a confirmed stay that has not ended. */
    public void removeRoom(String roomId) {
        database.inTransaction(connection -> {
            roomDao.lockById(connection, roomId).orElseThrow(
                    () -> new ValidationException("Room " + roomId + " does not exist."));
            LocalDate today = LocalDate.now();
            int upcoming = 0;
            for (Reservation reservation : reservationDao.findConfirmedByRoom(connection, roomId)) {
                if (reservation.getCheckOut().isAfter(today)) {
                    upcoming++;
                }
            }
            if (upcoming > 0) {
                throw new ValidationException("Room " + roomId + " has " + upcoming
                        + " current or upcoming reservation(s) and cannot be removed. "
                        + "Set it to Under Maintenance or cancel those reservations first.");
            }
            roomDao.deactivate(connection, roomId);
            return null;
        });
    }

    /** Filters rooms by any combination of type, status and bed type (a null criterion means "any"). */
    public List<Room> filterRooms(List<Room> rooms, RoomType roomType,
                                         RoomStatus status, BedType bedType) {
        List<Room> result = new ArrayList<>();
        for (Room room : rooms) {
            boolean typeMatches = roomType == null || room.getRoomType().equals(roomType);
            boolean statusMatches = status == null || room.getStatus() == status;
            boolean bedMatches = bedType == null || room.getBedType() == bedType;
            if (typeMatches && statusMatches && bedMatches) {
                result.add(room);
            }
        }
        return result;
    }
}
