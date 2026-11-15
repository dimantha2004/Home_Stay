package com.smartstay.controller;

import com.smartstay.SmartStayApp;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Reservation;
import com.smartstay.service.ReservationSearch;
import com.smartstay.service.ReservationService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Reservations screen: search, invoice viewing, modification and cancellation. */
public class ReservationController {

    private static final PseudoClass CANCELLED = PseudoClass.getPseudoClass("cancelled");

    @FXML
    private TableView<Reservation> reservationTable;
    @FXML
    private TextField bookingIdField;
    @FXML
    private TextField guestNameField;
    @FXML
    private DatePicker checkInFilterPicker;
    @FXML
    private Label resultLabel;

    private final ReservationService reservationService = new ReservationService();
    private ReservationSearch searchIndex = new ReservationSearch(List.of());

    @FXML
    private void initialize() {
        UiHelper.addColumn(reservationTable, "Booking #", r -> String.valueOf(r.getBookingId()));
        UiHelper.addColumn(reservationTable, "Guest", r -> r.getGuest().getFullName());
        UiHelper.addColumn(reservationTable, "Room", r -> r.getRoom().getRoomId());
        UiHelper.addColumn(reservationTable, "Type", r -> r.getRoom().getRoomType().getDisplayName());
        UiHelper.addColumn(reservationTable, "Check-in", r -> UiHelper.formatDate(r.getCheckIn()))
                .setSortable(false);
        UiHelper.addColumn(reservationTable, "Check-out", r -> UiHelper.formatDate(r.getCheckOut()))
                .setSortable(false);
        UiHelper.addColumn(reservationTable, "Nights", r -> String.valueOf(r.getNights()));
        UiHelper.addColumn(reservationTable, "Guests", r -> String.valueOf(r.getNumberOfGuests()));
        UiHelper.addColumn(reservationTable, "Status", r -> r.getStatus().getLabel());
        UiHelper.addColumn(reservationTable, "Payable", ReservationController::payableText)
                .setSortable(false);
        UiHelper.applyDateFormat(checkInFilterPicker);
        reservationTable.setPlaceholder(new Label("No reservations found."));
        reservationTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        // grey out cancelled reservations
        reservationTable.setRowFactory(table -> new TableRow<>() {
            @Override
            protected void updateItem(Reservation item, boolean empty) {
                super.updateItem(item, empty);
                pseudoClassStateChanged(CANCELLED, item != null && !item.isActive());
            }
        });
        UiHelper.run(this::reload);
    }

    @FXML
    private void handleSearchByBookingId() {
        UiHelper.run(() -> {
            int bookingId = parseBookingId(bookingIdField.getText());
            List<Reservation> result = searchIndex.findByBookingId(bookingId).map(List::of).orElse(List.of());
            show(result, "Booking #" + bookingId);
        });
    }

    @FXML
    private void handleSearchByGuestName() {
        UiHelper.run(() -> {
            String name = guestNameField.getText();
            if (name == null || name.isBlank()) {
                throw new ValidationException("Enter all or part of a guest's name.");
            }
            show(searchIndex.findByGuestName(name), "Guest name contains \"" + name.trim() + "\"");
        });
    }

    @FXML
    private void handleFilterByCheckIn() {
        UiHelper.run(() -> {
            LocalDate date = checkInFilterPicker.getValue();
            if (date == null) {
                throw new ValidationException("Please choose a check-in date.");
            }
            show(searchIndex.findByCheckInDate(date), "Checking in on " + UiHelper.formatDate(date));
        });
    }

    @FXML
    private void handleShowAll() {
        bookingIdField.clear();
        guestNameField.clear();
        checkInFilterPicker.setValue(null);
        UiHelper.run(this::reload);
    }

    @FXML
    private void handleViewInvoice() {
        UiHelper.run(() -> InvoiceController.showDialog(requireSelection()));
    }

    @FXML
    private void handleModify() {
        UiHelper.run(() -> {
            Reservation selected = requireSelection();
            reservationService.checkChangeAllowed(selected);   // fail before the user fills in the dialog
            showModifyDialog(selected).ifPresent(changes -> {
                Reservation updated = reservationService.modify(selected.getBookingId(),
                        changes.checkIn(), changes.checkOut(), changes.guests());
                reload();
                InvoiceController.showDialog(updated);
            });
        });
    }

    @FXML
    private void handleCancel() {
        UiHelper.run(() -> {
            Reservation selected = requireSelection();
            reservationService.checkChangeAllowed(selected);
            if (UiHelper.confirm("Cancel booking #" + selected.getBookingId() + " for "
                    + selected.getGuest().getFullName() + " (room " + selected.getRoom().getRoomId() + ", "
                    + UiHelper.formatDate(selected.getCheckIn()) + " to "
                    + UiHelper.formatDate(selected.getCheckOut()) + ")?\n\n"
                    + "The refundable advance of " + UiHelper.formatMoney(selected.getAdvancePaid())
                    + " will be returned to the guest.")) {
                reservationService.cancel(selected.getBookingId());
                reload();
                UiHelper.showInfo("Reservation cancelled",
                        "Booking #" + selected.getBookingId() + " was cancelled and its dates are free again.");
            }
        });
    }

    /** Reloads reservations from the database and rebuilds the search index. */
    private void reload() {
        searchIndex = reservationService.buildSearchIndex();
        show(searchIndex.getSortedByCheckIn(), "All reservations (sorted by check-in date)");
    }

    private void show(List<Reservation> reservations, String description) {
        reservationTable.setItems(FXCollections.observableArrayList(reservations));
        resultLabel.setText(description + " — " + reservations.size() + " result(s)");
    }

    private Reservation requireSelection() {
        Reservation selected = reservationTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            throw new ValidationException("Please select a reservation in the table first.");
        }
        return selected;
    }

    /** "LKR 5,400.00", "Refund LKR 3,400.00" when the advance exceeds the bill, or "Void" if cancelled. */
    private static String payableText(Reservation reservation) {
        if (!reservation.isActive()) {
            return "Void";
        }
        if (reservation.getInvoice() == null) {
            return "-";
        }
        if (reservation.getInvoice().isRefundDue()) {
            return "Refund " + UiHelper.formatMoney(reservation.getInvoice().getFinalAmount().negate());
        }
        return UiHelper.formatMoney(reservation.getInvoice().getFinalAmount());
    }

    private static int parseBookingId(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException | NullPointerException e) {
            throw new ValidationException("Booking ID must be a number, e.g. 1002.");
        }
    }

    /** New values entered in the modify dialog. */
    private record StayChanges(LocalDate checkIn, LocalDate checkOut, int guests) {
    }

    /** Dialog pre-filled with the current dates and guest count; empty if the user cancels. */
    private Optional<StayChanges> showModifyDialog(Reservation reservation) {
        DatePicker checkIn = new DatePicker(reservation.getCheckIn());
        DatePicker checkOut = new DatePicker(reservation.getCheckOut());
        UiHelper.configureStayPickers(checkIn, checkOut);
        int maxGuests = reservation.getRoom().getRoomType().getMaxOccupancy();
        Spinner<Integer> guests = new Spinner<>(1, maxGuests, Math.min(reservation.getNumberOfGuests(), maxGuests));

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(10);
        form.addRow(0, new Label("Check-in"), checkIn);
        form.addRow(1, new Label("Check-out"), checkOut);
        form.addRow(2, new Label("Guests (max " + maxGuests + ")"), guests);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Modify booking #" + reservation.getBookingId());
        dialog.setHeaderText("Room " + reservation.getRoom().getRoomId() + " · "
                + reservation.getGuest().getFullName() + "\nThe invoice will be recalculated.");
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource(SmartStayApp.STYLESHEET).toExternalForm());

        return dialog.showAndWait()
                .filter(button -> button == ButtonType.OK)
                .map(button -> new StayChanges(checkIn.getValue(), checkOut.getValue(), guests.getValue()));
    }
}
