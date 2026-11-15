package com.smartstay.service;

import com.smartstay.config.BookingPolicy;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.model.RoomType;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Enforces the brief's booking rules. */
public class ReservationValidator {

    /** Dates in user-facing messages, e.g. "11 Nov 2026". */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private final Clock clock;

    public ReservationValidator(Clock clock) {
        this.clock = clock;
    }

    /** Dates present, check-out after check-in, and check-in at least 2 days from today. */
    public void validateStayDates(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            throw new ValidationException("Please select both check-in and check-out dates.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new ValidationException(
                    "Check-out date must be after the check-in date (minimum stay is one night).");
        }
        LocalDate earliestCheckIn = LocalDate.now(clock).plusDays(BookingPolicy.MIN_DAYS_IN_ADVANCE);
        if (checkIn.isBefore(earliestCheckIn)) {
            throw new ValidationException("Bookings must be made at least "
                    + BookingPolicy.MIN_DAYS_IN_ADVANCE + " days in advance. The earliest possible "
                    + "check-in date is " + earliestCheckIn.format(DATE_FORMAT) + ".");
        }
    }

    /** At least one guest and no more than the room type's maximum occupancy. */
    public void validateGuestCount(RoomType roomType, int numberOfGuests) {
        if (numberOfGuests < 1) {
            throw new ValidationException("Number of guests must be at least 1.");
        }
        if (numberOfGuests > roomType.getMaxOccupancy()) {
            throw new ValidationException("A " + roomType.getDisplayName() + " room can accommodate at most "
                    + roomType.getMaxOccupancy() + " guests (" + roomType.getBaseCapacity()
                    + " included + extra guests).");
        }
    }

    /** Brief rule: reservations cannot be made if the room's status is not Available. */
    public void validateRoomBookable(Room room) {
        if (!room.isActive()) {
            throw new ValidationException("Room " + room.getRoomId() + " has been removed.");
        }
        if (room.getStatus() != RoomStatus.AVAILABLE) {
            throw new ValidationException("Room " + room.getRoomId() + " is currently "
                    + room.getStatus().getLabel() + " and cannot be reserved.");
        }
    }

    /** Rejects the stay if it overlaps any confirmed reservation in roomReservations. */
    public void validateNoOverlap(LocalDate checkIn, LocalDate checkOut,
                                  List<Reservation> roomReservations, int ignoreBookingId) {
        for (Reservation existing : roomReservations) {
            if (existing.getBookingId() != ignoreBookingId && existing.isActive()
                    && existing.overlaps(checkIn, checkOut)) {
                throw new ValidationException("Room " + existing.getRoom().getRoomId()
                        + " is already booked from " + existing.getCheckIn().format(DATE_FORMAT)
                        + " to " + existing.getCheckOut().format(DATE_FORMAT)
                        + " (booking #" + existing.getBookingId() + "). Please choose other dates or another room.");
            }
        }
    }

    /** Brief rule: no modification or cancellation within 24 hours of check-in. */
    public void validateChangeAllowed(Reservation reservation) {
        if (!reservation.isActive()) {
            throw new ValidationException(
                    "Reservation #" + reservation.getBookingId() + " is already cancelled.");
        }
        LocalDateTime cutoff = changeCutoff(reservation.getCheckIn());
        if (!LocalDateTime.now(clock).isBefore(cutoff)) {
            throw new ValidationException("Reservation #" + reservation.getBookingId()
                    + " can no longer be modified or cancelled: changes are not allowed within "
                    + BookingPolicy.CHANGE_CUTOFF_HOURS + " hours of check-in (deadline was "
                    + cutoff.toLocalDate().format(DATE_FORMAT) + " " + cutoff.toLocalTime() + ").");
        }
    }

    /** Last moment a change is allowed: check-in time on the check-in date minus 24 hours. */
    public LocalDateTime changeCutoff(LocalDate checkIn) {
        return checkIn.atTime(BookingPolicy.CHECK_IN_TIME)
                .minusHours(BookingPolicy.CHANGE_CUTOFF_HOURS);
    }
}
