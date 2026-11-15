package com.smartstay.controller;

import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.service.ReservationSearch;
import com.smartstay.service.ReservationService;
import com.smartstay.service.RoomService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Administrator overview: room and booking counts plus the next week's check-ins. */
public class DashboardController {

    private static final int UPCOMING_DAYS = 7;

    @FXML
    private Label dateLabel;
    @FXML
    private Label totalRoomsLabel;
    @FXML
    private Label availableRoomsLabel;
    @FXML
    private Label maintenanceRoomsLabel;
    @FXML
    private Label todayCheckInsLabel;
    @FXML
    private Label upcomingBookingsLabel;
    @FXML
    private TableView<Reservation> upcomingTable;

    private final RoomService roomService = new RoomService();
    private final ReservationService reservationService = new ReservationService();

    @FXML
    private void initialize() {
        UiHelper.addColumn(upcomingTable, "Check-in", r -> UiHelper.formatDate(r.getCheckIn()));
        UiHelper.addColumn(upcomingTable, "Booking #", r -> String.valueOf(r.getBookingId()));
        UiHelper.addColumn(upcomingTable, "Guest", r -> r.getGuest().getFullName());
        UiHelper.addColumn(upcomingTable, "Room", r -> r.getRoom().getRoomId());
        UiHelper.addColumn(upcomingTable, "Type", r -> r.getRoom().getRoomType().getDisplayName());
        UiHelper.addColumn(upcomingTable, "Nights", r -> String.valueOf(r.getNights()));
        UiHelper.addColumn(upcomingTable, "Guests", r -> String.valueOf(r.getNumberOfGuests()));
        upcomingTable.setPlaceholder(new Label("No check-ins in the next " + UPCOMING_DAYS + " days."));
        upcomingTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        UiHelper.run(this::refresh);
    }

    private void refresh() {
        LocalDate today = LocalDate.now();
        dateLabel.setText("Overview for " + UiHelper.formatDate(today));

        List<Room> rooms = roomService.findAllRooms();
        int available = 0;
        int maintenance = 0;
        for (Room room : rooms) {
            if (room.getStatus() == RoomStatus.AVAILABLE) {
                available++;
            } else if (room.getStatus() == RoomStatus.UNDER_MAINTENANCE) {
                maintenance++;
            }
        }
        totalRoomsLabel.setText(String.valueOf(rooms.size()));
        availableRoomsLabel.setText(String.valueOf(available));
        maintenanceRoomsLabel.setText(String.valueOf(maintenance));

        // Reservations are already sorted by check-in date in the search index.
        ReservationSearch search = reservationService.buildSearchIndex();
        int checkInsToday = 0;
        for (Reservation reservation : search.findByCheckInDate(today)) {   // binary search
            if (reservation.isActive()) {
                checkInsToday++;
            }
        }
        int upcoming = 0;
        List<Reservation> nextWeek = new ArrayList<>();
        LocalDate horizon = today.plusDays(UPCOMING_DAYS);
        for (Reservation reservation : search.getSortedByCheckIn()) {
            if (!reservation.isActive() || reservation.getCheckIn().isBefore(today)) {
                continue;
            }
            if (reservation.getCheckIn().isAfter(today)) {
                upcoming++;
            }
            if (!reservation.getCheckIn().isAfter(horizon)) {
                nextWeek.add(reservation);
            }
        }
        todayCheckInsLabel.setText(String.valueOf(checkInsToday));
        upcomingBookingsLabel.setText(String.valueOf(upcoming));
        upcomingTable.setItems(FXCollections.observableArrayList(nextWeek));
    }
}
