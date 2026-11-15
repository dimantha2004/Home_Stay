package com.smartstay.model;

import com.smartstay.exception.ValidationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** A guest's booking of one room for a date range. */
public class Reservation {

    private int bookingId;                 // 0 until saved; assigned by the database
    private final Guest guest;
    private final Room room;
    private LocalDate checkIn;
    private LocalDate checkOut;
    private int numberOfGuests;
    private final BigDecimal advancePaid;
    private ReservationStatus status;
    private final LocalDateTime createdAt;
    private Invoice invoice;

    public Reservation(int bookingId, Guest guest, Room room,
                              LocalDate checkIn, LocalDate checkOut, int numberOfGuests,
                              BigDecimal advancePaid, ReservationStatus status,
                              LocalDateTime createdAt) {
        if (guest == null || room == null) {
            throw new ValidationException("A reservation needs both a guest and a room.");
        }
        this.bookingId = bookingId;
        this.guest = guest;
        this.room = room;
        setStayDates(checkIn, checkOut);
        setNumberOfGuests(numberOfGuests);
        this.advancePaid = advancePaid;
        this.status = status;
        this.createdAt = createdAt;
    }

    public int getBookingId() {
        return bookingId;
    }

    public void setBookingId(int bookingId) {
        this.bookingId = bookingId;
    }

    public Guest getGuest() {
        return guest;
    }

    public Room getRoom() {
        return room;
    }

    public LocalDate getCheckIn() {
        return checkIn;
    }

    public LocalDate getCheckOut() {
        return checkOut;
    }

    /** Dates change together so the "check-out after check-in" invariant always holds. */
    public void setStayDates(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            throw new ValidationException("Please select both check-in and check-out dates.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new ValidationException("Check-out date must be after the check-in date.");
        }
        this.checkIn = checkIn;
        this.checkOut = checkOut;
    }

    public int getNumberOfGuests() {
        return numberOfGuests;
    }

    public void setNumberOfGuests(int numberOfGuests) {
        if (numberOfGuests < 1) {
            throw new ValidationException("Number of guests must be at least 1.");
        }
        this.numberOfGuests = numberOfGuests;
    }

    public BigDecimal getAdvancePaid() {
        return advancePaid;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public void setStatus(ReservationStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public void setInvoice(Invoice invoice) {
        this.invoice = invoice;
    }

    /** Number of nights = days between check-in and check-out. */
    public int getNights() {
        return (int) ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    /** Only confirmed reservations occupy a room; cancelled ones free their dates. */
    public boolean isActive() {
        return status == ReservationStatus.CONFIRMED;
    }

    /** Date-overlap test for half-open intervals [checkIn, checkOut) and [otherCheckIn, otherCheckOut). */
    public boolean overlaps(LocalDate otherCheckIn, LocalDate otherCheckOut) {
        return checkIn.isBefore(otherCheckOut) && otherCheckIn.isBefore(checkOut);
    }
}
