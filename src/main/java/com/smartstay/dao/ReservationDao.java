package com.smartstay.dao;

import com.smartstay.model.Reservation;
import com.smartstay.model.ReservationStatus;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Reservations, loaded together with their guest, room, room type and invoice in a single JOIN query. */
public class ReservationDao extends AbstractJdbcDao<Reservation, Integer> {

    private static final String SELECT_RESERVATIONS = "SELECT res.booking_id, res.check_in, res.check_out, "
            + "res.number_of_guests, res.advance_paid, res.status AS reservation_status, "
            + "res.created_at AS reservation_created_at, "
            + GuestDao.COLUMNS + ", " + RoomDao.COLUMNS + ", " + InvoiceDao.COLUMNS
            + " FROM reservations res"
            + " JOIN guests g ON g.guest_id = res.guest_id"
            + " JOIN rooms r ON r.room_id = res.room_id"
            + " JOIN room_types t ON t.type_code = r.type_code"
            + " LEFT JOIN invoices i ON i.booking_id = res.booking_id";

    private final GuestDao guestDao = new GuestDao();
    private final RoomDao roomDao = new RoomDao();
    private final InvoiceDao invoiceDao = new InvoiceDao();

    /** Confirmed reservations that have not yet ended - the only ones that can clash with a new booking. */
    public List<Reservation> findUpcomingConfirmed() {
        return queryList(SELECT_RESERVATIONS + " WHERE res.status = 'CONFIRMED' AND res.check_out > CURDATE()"
                + " ORDER BY res.check_in");
    }

    /** All confirmed reservations of one room, read inside the caller's (locking) transaction. */
    public List<Reservation> findConfirmedByRoom(Connection connection, String roomId) throws SQLException {
        return queryList(connection,
                SELECT_RESERVATIONS + " WHERE res.room_id = ? AND res.status = 'CONFIRMED'", roomId);
    }

    /** Inserts the reservation and returns the generated booking ID. */
    public int insert(Connection connection, Reservation reservation) throws SQLException {
        return executeInsert(connection,
                "INSERT INTO reservations (guest_id, room_id, check_in, check_out, number_of_guests, "
                        + "advance_paid, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                reservation.getGuest().getGuestId(), reservation.getRoom().getRoomId(),
                reservation.getCheckIn(), reservation.getCheckOut(), reservation.getNumberOfGuests(),
                reservation.getAdvancePaid(), reservation.getStatus(), reservation.getCreatedAt());
    }

    /** Saves modified dates and guest count. */
    public void updateStayDetails(Connection connection, Reservation reservation) throws SQLException {
        executeUpdate(connection,
                "UPDATE reservations SET check_in = ?, check_out = ?, number_of_guests = ? WHERE booking_id = ?",
                reservation.getCheckIn(), reservation.getCheckOut(), reservation.getNumberOfGuests(),
                reservation.getBookingId());
    }

    public void updateStatus(Connection connection, int bookingId, ReservationStatus status)
            throws SQLException {
        executeUpdate(connection, "UPDATE reservations SET status = ? WHERE booking_id = ?", status, bookingId);
    }

    @Override
    protected Reservation mapRow(ResultSet resultSet) throws SQLException {
        Reservation reservation = new Reservation(
                resultSet.getInt("booking_id"),
                guestDao.mapRow(resultSet),
                roomDao.mapRow(resultSet),
                resultSet.getObject("check_in", LocalDate.class),
                resultSet.getObject("check_out", LocalDate.class),
                resultSet.getInt("number_of_guests"),
                resultSet.getBigDecimal("advance_paid"),
                ReservationStatus.valueOf(resultSet.getString("reservation_status")),
                resultSet.getObject("reservation_created_at", LocalDateTime.class));
        if (resultSet.getObject("invoice_id") != null) {   // LEFT JOIN: invoice may be absent
            reservation.setInvoice(invoiceDao.mapRow(resultSet));
        }
        return reservation;
    }

    @Override
    protected String selectAllSql() {
        return SELECT_RESERVATIONS + " ORDER BY res.check_in, res.booking_id";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_RESERVATIONS + " WHERE res.booking_id = ?";
    }
}
