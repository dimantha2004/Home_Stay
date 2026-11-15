package com.smartstay.dao;

import com.smartstay.model.Administrator;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Administrator accounts (used only for login). */
public class AdminDao extends AbstractJdbcDao<Administrator, Integer> {

    private static final String SELECT_ADMINS =
            "SELECT admin_id, username, password_hash, salt, full_name, email FROM administrators";

    public Optional<Administrator> findByUsername(String username) {
        return queryOne(SELECT_ADMINS + " WHERE username = ?", username);
    }

    @Override
    protected Administrator mapRow(ResultSet resultSet) throws SQLException {
        return new Administrator(
                resultSet.getInt("admin_id"),
                resultSet.getString("username"),
                resultSet.getString("password_hash"),
                resultSet.getString("salt"),
                resultSet.getString("full_name"),
                resultSet.getString("email"));
    }

    @Override
    protected String selectAllSql() {
        return SELECT_ADMINS + " ORDER BY username";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_ADMINS + " WHERE admin_id = ?";
    }
}
