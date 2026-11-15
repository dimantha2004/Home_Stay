package com.smartstay.model;

import com.smartstay.exception.ValidationException;

import java.util.regex.Pattern;

/** Base class for every person known to the system (guests and administrators). */
public abstract class Person {

    /** Letters (any language), spaces, apostrophes, dots and hyphens. */
    private static final Pattern NAME_PATTERN = Pattern.compile("^[\\p{L} .'-]+$");
    /** Pragmatic e-mail check: local-part@domain.tld */
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
    private static final int MAX_LENGTH = 100;

    private String fullName;
    private String email;

    protected Person(String fullName, String email) {
        setFullName(fullName);
        setEmail(email);
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        String value = requireText(fullName, "Full name");
        if (value.length() > MAX_LENGTH || !NAME_PATTERN.matcher(value).matches()) {
            throw new ValidationException(
                    "Full name may contain only letters, spaces, apostrophes, dots and hyphens (max 100).");
        }
        this.fullName = value;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        String value = requireText(email, "Email address");
        if (value.length() > MAX_LENGTH || !EMAIL_PATTERN.matcher(value).matches()) {
            throw new ValidationException("Please enter a valid email address, e.g. name@example.com.");
        }
        this.email = value;
    }

    /** Polymorphic: each subclass describes its own role. */
    public abstract String getRole();

    /** Returns the trimmed value, or throws if it is null or blank. */
    protected static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(fieldName + " is required.");
        }
        return value.trim();
    }
}
