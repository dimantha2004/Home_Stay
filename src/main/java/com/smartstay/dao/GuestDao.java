package com.smartstay.dao;

import com.smartstay.model.Guest;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Registered guest records. */
public class GuestDao extends AbstractJdbcDao<Guest, Integer> {

    /** Column list reused by queries that join guests (alias g). */
    static final String COLUMNS = "g.guest_id, g.nic_passport, g.full_name, g.contact_number, g.email";

    private static final String SELECT_GUESTS = "SELECT " + COLUMNS + " FROM guests g";

    public Optional<Guest> findByNicPassport(String nicPassport) {
        return queryOne(SELECT_GUESTS + " WHERE g.nic_passport = ?", nicPassport);
    }

    /** Inserts the guest and returns the generated guest ID. */
    public int insert(Connection connection, Guest guest) throws SQLException {
        return executeInsert(connection,
                "INSERT INTO guests (nic_passport, full_name, contact_number, email) VALUES (?, ?, ?, ?)",
                guest.getNicPassport(), guest.getFullName(), guest.getContactNumber(), guest.getEmail());
    }

    @Override
    protected Guest mapRow(ResultSet resultSet) throws SQLException {
        return new Guest(
                resultSet.getInt("guest_id"),
                resultSet.getString("nic_passport"),
                resultSet.getString("full_name"),
                resultSet.getString("contact_number"),
                resultSet.getString("email"));
    }

    @Override
    protected String selectAllSql() {
        return SELECT_GUESTS + " ORDER BY g.full_name";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_GUESTS + " WHERE g.guest_id = ?";
    }
}
