package com.smartstay.config;

import java.sql.Connection;
import java.sql.SQLException;

/** A unit of database work executed inside a transaction by DatabaseConnection#inTransaction(SqlWork). */
@FunctionalInterface
public interface SqlWork<R> {

    R run(Connection connection) throws SQLException;
}
