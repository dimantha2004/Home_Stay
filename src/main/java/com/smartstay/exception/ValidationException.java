package com.smartstay.exception;

/** Thrown when user input or a business rule is violated (e.g. */
public class ValidationException extends RuntimeException {

    public ValidationException(String message) {
        super(message);
    }
}
