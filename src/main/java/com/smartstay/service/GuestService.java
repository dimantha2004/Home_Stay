package com.smartstay.service;

import com.smartstay.config.DatabaseConnection;
import com.smartstay.dao.GuestDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Guest;

import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Guest registration and guest record search. */
public class GuestService {

    private final GuestDao guestDao = new GuestDao();
    private final DatabaseConnection database = DatabaseConnection.getInstance();

    /** Registers a guest. */
    public Guest register(String nicPassport, String fullName, String contactNumber, String email) {
        Guest guest = new Guest(0, nicPassport, fullName, contactNumber, email);
        int guestId = database.inTransaction(connection -> {
            try {
                return guestDao.insert(connection, guest);
            } catch (SQLIntegrityConstraintViolationException duplicate) {
                throw new ValidationException(
                        "A guest with NIC/Passport " + guest.getNicPassport() + " is already registered.");
            }
        });
        guest.setGuestId(guestId);
        return guest;
    }

    public List<Guest> findAll() {
        return guestDao.findAll();
    }

    public Optional<Guest> findByNicPassport(String nicPassport) {
        if (nicPassport == null || nicPassport.isBlank()) {
            return Optional.empty();
        }
        return guestDao.findByNicPassport(nicPassport.trim().toUpperCase(Locale.ROOT));
    }

    /** Linear search over all guests: case-insensitive substring match on the name or NIC/Passport. */
    public List<Guest> search(String query) {
        List<Guest> guests = findAll();
        if (query == null || query.isBlank()) {
            return guests;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        List<Guest> matches = new ArrayList<>();
        for (Guest guest : guests) {
            if (guest.getFullName().toLowerCase(Locale.ROOT).contains(needle)
                    || guest.getNicPassport().toLowerCase(Locale.ROOT).contains(needle)) {
                matches.add(guest);
            }
        }
        return matches;
    }
}
