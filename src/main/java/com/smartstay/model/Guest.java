package com.smartstay.model;

import com.smartstay.exception.ValidationException;

import java.util.Locale;
import java.util.regex.Pattern;

/** A registered hotel guest (brief: NIC/Passport, full name, contact number, email). */
public class Guest extends Person {

    /** 6-12 letters/digits. */
    private static final Pattern NIC_PASSPORT_PATTERN = Pattern.compile("^[A-Z0-9]{6,12}$");
    /** Optional leading +, then 9-15 digits (local 07XXXXXXXX or international). */
    private static final Pattern CONTACT_PATTERN = Pattern.compile("^\\+?[0-9]{9,15}$");

    private int guestId;              // 0 until saved; assigned by the database
    private final String nicPassport; // identity document never changes
    private String contactNumber;

    public Guest(int guestId, String nicPassport, String fullName, String contactNumber, String email) {
        super(fullName, email);
        String nic = requireText(nicPassport, "NIC/Passport number").toUpperCase(Locale.ROOT);
        if (!NIC_PASSPORT_PATTERN.matcher(nic).matches()) {
            throw new ValidationException(
                    "NIC/Passport must be 6-12 letters or digits (e.g. 199012345678, 958765432V, N1234567).");
        }
        this.guestId = guestId;
        this.nicPassport = nic;
        setContactNumber(contactNumber);
    }

    public int getGuestId() {
        return guestId;
    }

    public void setGuestId(int guestId) {
        this.guestId = guestId;
    }

    public String getNicPassport() {
        return nicPassport;
    }

    public String getContactNumber() {
        return contactNumber;
    }

    /** Spaces and hyphens are ignored, so "077-123 4567" is stored as "0771234567". */
    public void setContactNumber(String contactNumber) {
        String value = requireText(contactNumber, "Contact number").replaceAll("[\\s-]", "");
        if (!CONTACT_PATTERN.matcher(value).matches()) {
            throw new ValidationException(
                    "Contact number must be 9-15 digits, optionally starting with + (e.g. 0771234567).");
        }
        this.contactNumber = value;
    }

    @Override
    public String getRole() {
        return "Guest";
    }

    @Override
    public String toString() {
        return getFullName() + " (" + nicPassport + ")";
    }
}
