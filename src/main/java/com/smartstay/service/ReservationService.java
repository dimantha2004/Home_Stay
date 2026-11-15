package com.smartstay.service;

import com.smartstay.billing.InvoiceCalculator;
import com.smartstay.config.BookingPolicy;
import com.smartstay.config.DatabaseConnection;
import com.smartstay.dao.InvoiceDao;
import com.smartstay.dao.ReservationDao;
import com.smartstay.dao.RoomDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Guest;
import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;
import com.smartstay.model.Room;
import com.smartstay.model.RoomType;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Reservation use cases: availability search, booking, modification, cancellation and listing. */
public class ReservationService {

    private final ReservationDao reservationDao = new ReservationDao();
    private final RoomDao roomDao = new RoomDao();
    private final InvoiceDao invoiceDao = new InvoiceDao();
    private final DatabaseConnection database = DatabaseConnection.getInstance();
    private final ReservationValidator validator =
            new ReservationValidator(Clock.systemDefaultZone());
    private final InvoiceCalculator calculator = new InvoiceCalculator();
    private final AvailabilityFinder availabilityFinder = new AvailabilityFinder();

    /** Guest search: available rooms of a type (null = any) for the given dates. */
    public List<Room> findAvailableRooms(RoomType roomType, LocalDate checkIn, LocalDate checkOut) {
        validator.validateStayDates(checkIn, checkOut);
        return availabilityFinder.findAvailableRooms(roomDao.findAllActive(),
                reservationDao.findUpcomingConfirmed(), roomType, checkIn, checkOut);
    }

    /** Makes a reservation and its invoice atomically. */
    public Reservation book(Guest guest, String roomId, int numberOfGuests,
                                   LocalDate checkIn, LocalDate checkOut) {
        if (guest == null || guest.getGuestId() <= 0) {
            throw new ValidationException("Please select a registered guest before booking.");
        }
        validator.validateStayDates(checkIn, checkOut);

        return database.inTransaction(connection -> {
            // Lock the room: a concurrent booking of the same room waits here until we commit,
            // so the overlap check below always sees every committed reservation.
            Room room = roomDao.lockById(connection, roomId).orElseThrow(
                    () -> new ValidationException("Room " + roomId + " does not exist."));
            validator.validateRoomBookable(room);
            validator.validateGuestCount(room.getRoomType(), numberOfGuests);
            validator.validateNoOverlap(checkIn, checkOut,
                    reservationDao.findConfirmedByRoom(connection, roomId), 0);

            Reservation reservation = new Reservation(0, guest, room, checkIn, checkOut,
                    numberOfGuests, BookingPolicy.BOOKING_ADVANCE,
                    ReservationStatus.CONFIRMED, LocalDateTime.now());
            reservation.setBookingId(reservationDao.insert(connection, reservation));

            Invoice invoice = calculator.calculate(reservation);
            invoice.setInvoiceId(invoiceDao.insert(connection, reservation.getBookingId(), invoice));
            reservation.setInvoice(invoice);
            return reservation;
        });
    }

    /** Changes dates and/or guest count of an existing reservation and recalculates its invoice. */
    public Reservation modify(int bookingId, LocalDate checkIn, LocalDate checkOut, int numberOfGuests) {
        Reservation reservation = findExisting(bookingId);
        validator.validateChangeAllowed(reservation);
        validator.validateStayDates(checkIn, checkOut);
        String roomId = reservation.getRoom().getRoomId();

        return database.inTransaction(connection -> {
            Room room = roomDao.lockById(connection, roomId).orElseThrow(
                    () -> new ValidationException("Room " + roomId + " does not exist."));
            validator.validateRoomBookable(room);
            validator.validateGuestCount(room.getRoomType(), numberOfGuests);
            validator.validateNoOverlap(checkIn, checkOut,
                    reservationDao.findConfirmedByRoom(connection, roomId), bookingId);

            reservation.setStayDates(checkIn, checkOut);
            reservation.setNumberOfGuests(numberOfGuests);
            reservationDao.updateStayDetails(connection, reservation);

            Invoice invoice = calculator.calculate(reservation);
            if (reservation.getInvoice() != null) {
                invoice.setInvoiceId(reservation.getInvoice().getInvoiceId());
            }
            invoiceDao.update(connection, bookingId, invoice);
            reservation.setInvoice(invoice);
            return reservation;
        });
    }

    /** Lets the UI reject a change (24-hour rule, already cancelled) before asking for new details. */
    public void checkChangeAllowed(Reservation reservation) {
        validator.validateChangeAllowed(reservation);
    }

    /** Cancels an eligible reservation; its dates become free and the advance is refundable. */
    public void cancel(int bookingId) {
        Reservation reservation = findExisting(bookingId);
        validator.validateChangeAllowed(reservation);
        database.inTransaction(connection -> {
            reservationDao.updateStatus(connection, bookingId, ReservationStatus.CANCELLED);
            return null;
        });
        reservation.setStatus(ReservationStatus.CANCELLED);
    }

    public List<Reservation> findAll() {
        return reservationDao.findAll();
    }

    /** Loads all reservations into a fresh in-memory search index. */
    public ReservationSearch buildSearchIndex() {
        return new ReservationSearch(findAll());
    }

    private Reservation findExisting(int bookingId) {
        return reservationDao.findById(bookingId).orElseThrow(
                () -> new ValidationException("Booking #" + bookingId + " was not found."));
    }
}
