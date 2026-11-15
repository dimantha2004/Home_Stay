package com.smartstay.service;

import com.smartstay.model.Reservation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** In-memory search index over a snapshot of reservations. */
public class ReservationSearch {

    /** Order: check-in date, then booking ID for a stable, predictable order. */
    public static final Comparator<Reservation> BY_CHECK_IN =
            Comparator.comparing(Reservation::getCheckIn)
                    .thenComparingInt(Reservation::getBookingId);

    private final HashMap<Integer, Reservation> byBookingId = new HashMap<>();
    private final ArrayList<Reservation> sortedByCheckIn;

    /** Builds both indexes: O(n) for the map + O(n log n) for the sort (TimSort). */
    public ReservationSearch(Collection<Reservation> reservations) {
        for (Reservation reservation : reservations) {
            byBookingId.put(reservation.getBookingId(), reservation);
        }
        sortedByCheckIn = new ArrayList<>(reservations);
        sortedByCheckIn.sort(BY_CHECK_IN);
    }

    /** Search by booking ID - O(1) average. */
    public Optional<Reservation> findByBookingId(int bookingId) {
        return Optional.ofNullable(byBookingId.get(bookingId));
    }

    /** Search by guest name - case-insensitive "contains" match, so "pere" finds "Nimal Perera". */
    public List<Reservation> findByGuestName(String namePart) {
        List<Reservation> matches = new ArrayList<>();
        if (namePart == null || namePart.isBlank()) {
            return matches;
        }
        String needle = namePart.trim().toLowerCase(Locale.ROOT);
        for (Reservation reservation : sortedByCheckIn) {
            if (reservation.getGuest().getFullName().toLowerCase(Locale.ROOT).contains(needle)) {
                matches.add(reservation);
            }
        }
        return matches;
    }

    /** All reservations checking in on date. */
    public List<Reservation> findByCheckInDate(LocalDate date) {
        List<Reservation> matches = new ArrayList<>();
        for (int i = lowerBound(date); i < sortedByCheckIn.size()
                && sortedByCheckIn.get(i).getCheckIn().equals(date); i++) {
            matches.add(sortedByCheckIn.get(i));
        }
        return matches;
    }

    /** All reservations ordered by check-in date (read-only view). */
    public List<Reservation> getSortedByCheckIn() {
        return Collections.unmodifiableList(sortedByCheckIn);
    }

    /** Binary search: index of the first reservation whose check-in is on or after date (size() if none). */
    private int lowerBound(LocalDate date) {
        int low = 0;
        int high = sortedByCheckIn.size();
        while (low < high) {
            int mid = (low + high) >>> 1;   // unsigned shift avoids int overflow
            if (sortedByCheckIn.get(mid).getCheckIn().isBefore(date)) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }
}
