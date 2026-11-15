package com.smartstay.exception;

/** Thrown when the database cannot be reached or a SQL statement fails. */
public class DataAccessException extends RuntimeException {

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
