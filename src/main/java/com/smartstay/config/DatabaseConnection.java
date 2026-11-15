package com.smartstay.config;

import com.smartstay.exception.DataAccessException;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Singleton that owns the database settings and hands out JDBC connections. */
public final class DatabaseConnection {

    private static final String CONFIG_FILE = "/config/db.properties";

    private static DatabaseConnection instance;

    private final String url;
    private final String username;
    private final String password;

    /** Private constructor: the only instance is created by {@link #getInstance()}. */
    private DatabaseConnection() {
        Properties properties = new Properties();
        try (InputStream input = DatabaseConnection.class.getResourceAsStream(CONFIG_FILE)) {
            if (input == null) {
                throw new DataAccessException("Configuration file not found: " + CONFIG_FILE, null);
            }
            properties.load(input);
        } catch (IOException e) {
            throw new DataAccessException("Could not read " + CONFIG_FILE, e);
        }
        this.url = properties.getProperty("db.url");
        this.username = properties.getProperty("db.username");
        this.password = properties.getProperty("db.password");
    }

    /** Lazily creates the single instance; synchronized so two threads cannot create two. */
    public static synchronized DatabaseConnection getInstance() {
        if (instance == null) {
            instance = new DatabaseConnection();
        }
        return instance;
    }

    /** Opens a new connection. The caller must close it (use try-with-resources). */
    public Connection getConnection() {
        try {
            return DriverManager.getConnection(url, username, password);
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Cannot connect to the database. Check that MySQL is running and that "
                            + "config/db.properties is correct.", e);
        }
    }

    /** Runs work as one atomic transaction: commit if it completes, roll back if it throws. */
    public <R> R inTransaction(SqlWork<R> work) {
        try (Connection connection = getConnection()) {
            connection.setAutoCommit(false);
            try {
                R result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e; // SQLException is wrapped below; RuntimeException propagates unchanged
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database operation failed: " + e.getMessage(), e);
        }
    }
}
