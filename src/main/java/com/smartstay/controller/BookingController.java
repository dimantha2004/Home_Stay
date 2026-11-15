package com.smartstay.controller;

import com.smartstay.config.BookingPolicy;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Guest;
import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomType;
import com.smartstay.service.GuestService;
import com.smartstay.service.ReservationService;
import com.smartstay.service.RoomService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/** Guest booking flow: search available rooms by type and dates, identify the guest, book. */
public class BookingController {

    @FXML
    private ComboBox<RoomType> roomTypeCombo;
    @FXML
    private DatePicker checkInPicker;
    @FXML
    private DatePicker checkOutPicker;
    @FXML
    private Label resultLabel;
    @FXML
    private TableView<Room> availableRoomTable;
    @FXML
    private Label selectedRoomLabel;
    @FXML
    private TextField nicPassportField;
    @FXML
    private Label guestNameLabel;
    @FXML
    private Spinner<Integer> guestCountSpinner;
    @FXML
    private Label capacityHintLabel;

    private final RoomService roomService = new RoomService();
    private final GuestService guestService = new GuestService();
    private final ReservationService reservationService = new ReservationService();
    private final Label emptyTableLabel = new Label("Choose a room type and dates, then press Search availability.");

    @FXML
    private void initialize() {
        UiHelper.run(() -> roomTypeCombo.setItems(
                FXCollections.observableArrayList(roomService.findAllRoomTypes())));
        UiHelper.keepPromptText(roomTypeCombo);
        UiHelper.configureStayPickers(checkInPicker, checkOutPicker);

        UiHelper.addColumn(availableRoomTable, "Room", Room::getRoomId);
        UiHelper.addColumn(availableRoomTable, "Type", r -> r.getRoomType().getDisplayName());
        UiHelper.addColumn(availableRoomTable, "Bed", r -> r.getBedType().getLabel());
        UiHelper.addColumn(availableRoomTable, "Daily rate", r -> UiHelper.formatMoney(r.getDailyRate()))
                .setSortable(false);
        UiHelper.addColumn(availableRoomTable, "Breakfast",
                r -> r.getRoomType().hasComplimentaryBreakfast() ? "Included" : "Not included");
        UiHelper.addColumn(availableRoomTable, "Sleeps", r -> r.getRoomType().getBaseCapacity()
                + " (max " + r.getRoomType().getMaxOccupancy() + ")");
        availableRoomTable.setPlaceholder(emptyTableLabel);
        availableRoomTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        availableRoomTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldRoom, room) -> showSelectedRoom(room));
        showSelectedRoom(null);
    }

    @FXML
    private void handleSearchAvailability() {
        UiHelper.run(() -> {
            LocalDate checkIn = checkInPicker.getValue();
            LocalDate checkOut = checkOutPicker.getValue();
            List<Room> rooms = reservationService.findAvailableRooms(roomTypeCombo.getValue(), checkIn, checkOut);
            availableRoomTable.setItems(FXCollections.observableArrayList(rooms));
            long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
            String typeText = roomTypeCombo.getValue() == null ? "" : roomTypeCombo.getValue() + " ";
            resultLabel.setText(rooms.size() + " " + typeText + "room(s) available from "
                    + UiHelper.formatDate(checkIn) + " to " + UiHelper.formatDate(checkOut)
                    + " (" + nights + " night" + (nights == 1 ? "" : "s") + ").");
            emptyTableLabel.setText("No rooms are available for these dates. Try another room type or dates.");
        });
    }

    /** Looks up the guest so the user can confirm who is booking before pressing Book. */
    @FXML
    private void handleFindGuest() {
        UiHelper.run(() -> {
            Optional<Guest> guest = guestService.findByNicPassport(nicPassportField.getText());
            guestNameLabel.getStyleClass().removeAll("success-label", "error-label");
            if (guest.isPresent()) {
                guestNameLabel.setText("✓ " + guest.get().getFullName() + " · " + guest.get().getEmail());
                guestNameLabel.getStyleClass().add("success-label");
            } else {
                guestNameLabel.setText("No guest found with this NIC/Passport. Please register first.");
                guestNameLabel.getStyleClass().add("error-label");
            }
        });
    }

    @FXML
    private void handleBook() {
        UiHelper.run(() -> {
            Room room = availableRoomTable.getSelectionModel().getSelectedItem();
            if (room == null) {
                throw new ValidationException("Please search and select an available room first.");
            }
            Guest guest = guestService.findByNicPassport(nicPassportField.getText()).orElseThrow(
                    () -> new ValidationException(
                            "Enter the NIC/Passport of a registered guest. New guests must register first."));
            int guests = guestCountSpinner.getValue();
            LocalDate checkIn = checkInPicker.getValue();
            LocalDate checkOut = checkOutPicker.getValue();
            if (checkIn == null || checkOut == null) {
                throw new ValidationException("Please select both check-in and check-out dates.");
            }
            boolean confirmed = UiHelper.confirm("Book room " + room.getRoomId() + " ("
                    + room.getRoomType() + ") for " + guest.getFullName() + "?\n\n"
                    + UiHelper.formatDate(checkIn) + " to " + UiHelper.formatDate(checkOut)
                    + ", " + guests + " guest(s).\n"
                    + "A refundable advance of " + UiHelper.formatMoney(BookingPolicy.BOOKING_ADVANCE)
                    + " is charged now.");
            if (!confirmed) {
                return;
            }
            Reservation reservation = reservationService.book(guest, room.getRoomId(), guests, checkIn, checkOut);
            InvoiceController.showDialog(reservation);
            handleSearchAvailability();   // the booked room disappears from the results
        });
    }

    /** Shows the selected room and limits the guest spinner to its maximum occupancy. */
    private void showSelectedRoom(Room room) {
        SpinnerValueFactory.IntegerSpinnerValueFactory factory =
                (SpinnerValueFactory.IntegerSpinnerValueFactory) guestCountSpinner.getValueFactory();
        if (room == null) {
            selectedRoomLabel.setText("Select a room from the results.");
            capacityHintLabel.setText("");
            return;
        }
        RoomType type = room.getRoomType();
        selectedRoomLabel.setText("Room " + room.getRoomId() + " · " + type + " · " + room.getBedType()
                + " bed\n" + UiHelper.formatMoney(type.getDailyRate()) + " per night");
        factory.setMax(type.getMaxOccupancy());
        capacityHintLabel.setText(type.getBaseCapacity() + " guests included. Each extra guest (up to "
                + type.getMaxOccupancy() + " in total) costs " + UiHelper.formatMoney(type.getExtraGuestCharge())
                + " per night.");
    }
}
