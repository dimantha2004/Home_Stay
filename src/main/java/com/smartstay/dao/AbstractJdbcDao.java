package com.smartstay.dao;

import com.smartstay.config.DatabaseConnection;
import com.smartstay.exception.DataAccessException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Template Method pattern: the JDBC plumbing (open, bind, execute, map, close) is written once here. */
public abstract class AbstractJdbcDao<T, K> implements Dao<T, K> {

    protected final DatabaseConnection database;

    protected AbstractJdbcDao() {
        this.database = DatabaseConnection.getInstance();
    }

    @Override
    public Optional<T> findById(K id) {
        return queryOne(selectByIdSql(), id);
    }

    @Override
    public List<T> findAll() {
        return queryList(selectAllSql());
    }

    /** Converts the current ResultSet row into an entity. */
    protected abstract T mapRow(ResultSet resultSet) throws SQLException;

    protected abstract String selectAllSql();

    /** Must contain exactly one '?' for the primary key. */
    protected abstract String selectByIdSql();

    /** Runs a query on its own short-lived connection. */
    protected List<T> queryList(String sql, Object... params) {
        try (Connection connection = database.getConnection()) {
            return queryList(connection, sql, params);
        } catch (SQLException e) {
            throw new DataAccessException("Could not load data: " + e.getMessage(), e);
        }
    }

    /** Runs a query on the caller's connection (e.g. inside a transaction). */
    protected List<T> queryList(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (resultSet.next()) {
                    results.add(mapRow(resultSet));
                }
                return results;
            }
        }
    }

    protected Optional<T> queryOne(String sql, Object... params) {
        List<T> results = queryList(sql, params);
        return results.isEmpty() ? Optional.empty() : Optional.of(results.get(0));
    }

    /** Executes INSERT/UPDATE/DELETE and returns the number of affected rows. */
    protected int executeUpdate(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            return statement.executeUpdate();
        }
    }

    /** Executes an INSERT and returns the AUTO_INCREMENT key the database generated. */
    protected int executeInsert(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, params);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No generated key returned for: " + sql);
                }
                return keys.getInt(1);
            }
        }
    }

    /** Binds parameters in order; enums are stored by name (matches the MySQL ENUM values). */
    private static void bind(PreparedStatement statement, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object value = params[i];
            if (value instanceof Enum<?> enumValue) {
                statement.setString(i + 1, enumValue.name());
            } else {
                statement.setObject(i + 1, value); // LocalDate, BigDecimal, String, Integer, ...
            }
        }
    }
}
