package com.smartstay.model;

import com.smartstay.exception.ValidationException;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Pattern;

/** A physical hotel room. Its daily rate comes from its room type (brief: "room-type specific"). */
public class Room {

    /** 1-10 letters, digits or hyphens, e.g. "101" or "A-12". */
    private static final Pattern ROOM_ID_PATTERN = Pattern.compile("^[A-Z0-9-]{1,10}$");

    private final String roomId;
    private RoomType roomType;
    private BedType bedType;
    private RoomStatus status;
    private boolean active = true;   // false = removed (soft delete keeps booking history)

    public Room(String roomId, RoomType roomType, BedType bedType, RoomStatus status) {
        if (roomId == null || roomId.isBlank()) {
            throw new ValidationException("Room ID is required.");
        }
        String id = roomId.trim().toUpperCase(Locale.ROOT);
        if (!ROOM_ID_PATTERN.matcher(id).matches()) {
            throw new ValidationException("Room ID must be 1-10 letters, digits or hyphens (e.g. 101).");
        }
        this.roomId = id;
        setRoomType(roomType);
        setBedType(bedType);
        setStatus(status);
    }

    public String getRoomId() {
        return roomId;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public void setRoomType(RoomType roomType) {
        if (roomType == null) {
            throw new ValidationException("Please select a room type.");
        }
        this.roomType = roomType;
    }

    public BedType getBedType() {
        return bedType;
    }

    public void setBedType(BedType bedType) {
        if (bedType == null) {
            throw new ValidationException("Please select a bed type.");
        }
        this.bedType = bedType;
    }

    public RoomStatus getStatus() {
        return status;
    }

    public void setStatus(RoomStatus status) {
        if (status == null) {
            throw new ValidationException("Please select an availability status.");
        }
        this.status = status;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    /** Delegates to the room type, so the rate is never stored twice. */
    public BigDecimal getDailyRate() {
        return roomType.getDailyRate();
    }

    /** Brief rule: only rooms whose status is Available can be reserved. */
    public boolean isBookable() {
        return active && status == RoomStatus.AVAILABLE;
    }
}
