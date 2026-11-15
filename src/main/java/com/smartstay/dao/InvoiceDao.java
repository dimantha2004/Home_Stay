package com.smartstay.dao;

import com.smartstay.model.Invoice;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

/** Stores invoice snapshots (one per reservation). */
public class InvoiceDao extends AbstractJdbcDao<Invoice, Integer> {

    /** Column list (alias i); some columns are aliased because room_types has the same names. */
    static final String COLUMNS = "i.invoice_id, i.nights, i.daily_rate AS inv_daily_rate, i.extra_guests, "
            + "i.base_charge, i.extra_guest_charge AS inv_extra_guest_charge, i.discount, "
            + "i.tax_rate AS inv_tax_rate, i.tax, i.advance, i.final_amount, i.generated_at";

    private static final String SELECT_INVOICES = "SELECT " + COLUMNS + " FROM invoices i";

    /** Inserts the invoice for a booking and returns the generated invoice ID. */
    public int insert(Connection connection, int bookingId, Invoice invoice) throws SQLException {
        return executeInsert(connection,
                "INSERT INTO invoices (booking_id, nights, daily_rate, extra_guests, base_charge, "
                        + "extra_guest_charge, discount, tax_rate, tax, advance, final_amount, generated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                bookingId, invoice.getNights(), invoice.getDailyRate(), invoice.getExtraGuests(),
                invoice.getBaseCharge(), invoice.getExtraGuestCharge(), invoice.getDiscount(),
                invoice.getTaxRate(), invoice.getTax(), invoice.getAdvance(), invoice.getFinalAmount(),
                invoice.getGeneratedAt());
    }

    /** Replaces the invoice amounts after a reservation is modified. */
    public void update(Connection connection, int bookingId, Invoice invoice) throws SQLException {
        executeUpdate(connection,
                "UPDATE invoices SET nights = ?, daily_rate = ?, extra_guests = ?, base_charge = ?, "
                        + "extra_guest_charge = ?, discount = ?, tax_rate = ?, tax = ?, advance = ?, "
                        + "final_amount = ?, generated_at = ? WHERE booking_id = ?",
                invoice.getNights(), invoice.getDailyRate(), invoice.getExtraGuests(), invoice.getBaseCharge(),
                invoice.getExtraGuestCharge(), invoice.getDiscount(), invoice.getTaxRate(), invoice.getTax(),
                invoice.getAdvance(), invoice.getFinalAmount(), invoice.getGeneratedAt(), bookingId);
    }

    @Override
    protected Invoice mapRow(ResultSet resultSet) throws SQLException {
        return new Invoice(
                resultSet.getInt("invoice_id"),
                resultSet.getInt("nights"),
                resultSet.getBigDecimal("inv_daily_rate"),
                resultSet.getInt("extra_guests"),
                resultSet.getBigDecimal("base_charge"),
                resultSet.getBigDecimal("inv_extra_guest_charge"),
                resultSet.getBigDecimal("discount"),
                resultSet.getBigDecimal("inv_tax_rate"),
                resultSet.getBigDecimal("tax"),
                resultSet.getBigDecimal("advance"),
                resultSet.getBigDecimal("final_amount"),
                resultSet.getObject("generated_at", LocalDateTime.class));
    }

    @Override
    protected String selectAllSql() {
        return SELECT_INVOICES + " ORDER BY i.invoice_id";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_INVOICES + " WHERE i.invoice_id = ?";
    }
}
