package com.smartstay.controller;

import com.smartstay.exception.ValidationException;
import com.smartstay.model.BedType;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;
import com.smartstay.model.RoomType;
import com.smartstay.service.RoomService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.List;

/** Administrator room management: add, update, remove, change status, view and filter rooms. */
public class RoomController {

    @FXML
    private TableView<Room> roomTable;
    @FXML
    private Label formTitleLabel;
    @FXML
    private TextField roomIdField;
    @FXML
    private ComboBox<RoomType> roomTypeCombo;
    @FXML
    private ComboBox<BedType> bedTypeCombo;
    @FXML
    private ComboBox<RoomStatus> statusCombo;
    @FXML
    private ComboBox<RoomType> filterTypeCombo;
    @FXML
    private ComboBox<RoomStatus> filterStatusCombo;
    @FXML
    private ComboBox<BedType> filterBedCombo;
    @FXML
    private Button addButton;
    @FXML
    private Button updateButton;
    @FXML
    private Button removeButton;

    private final RoomService roomService = new RoomService();
    private List<Room> allRooms = List.of();

    @FXML
    private void initialize() {
        UiHelper.addColumn(roomTable, "Room ID", Room::getRoomId);
        UiHelper.addColumn(roomTable, "Type", r -> r.getRoomType().getDisplayName());
        UiHelper.addColumn(roomTable, "Bed", r -> r.getBedType().getLabel());
        UiHelper.addColumn(roomTable, "Daily rate", r -> UiHelper.formatMoney(r.getDailyRate()))
                .setSortable(false);
        UiHelper.addColumn(roomTable, "Breakfast", r -> r.getRoomType().hasComplimentaryBreakfast() ? "Yes" : "No");
        UiHelper.addColumn(roomTable, "Capacity", r -> r.getRoomType().getBaseCapacity()
                + " (max " + r.getRoomType().getMaxOccupancy() + ")");
        UiHelper.addColumn(roomTable, "Status", r -> r.getStatus().getLabel());
        roomTable.setPlaceholder(new Label("No rooms match the selected filters."));
        roomTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        roomTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldRoom, room) -> showInForm(room));

        UiHelper.run(() -> {
            List<RoomType> roomTypes = roomService.findAllRoomTypes();
            roomTypeCombo.setItems(FXCollections.observableArrayList(roomTypes));
            filterTypeCombo.setItems(FXCollections.observableArrayList(roomTypes));
        });
        bedTypeCombo.setItems(FXCollections.observableArrayList(BedType.values()));
        filterBedCombo.setItems(FXCollections.observableArrayList(BedType.values()));
        statusCombo.setItems(FXCollections.observableArrayList(RoomStatus.values()));
        filterStatusCombo.setItems(FXCollections.observableArrayList(RoomStatus.values()));
        statusCombo.setValue(RoomStatus.AVAILABLE);
        for (ComboBox<?> combo : List.of(roomTypeCombo, bedTypeCombo, filterTypeCombo, filterStatusCombo, filterBedCombo)) {
            UiHelper.keepPromptText(combo);
        }
        setEditMode(false);
        UiHelper.run(this::refreshTable);
    }

    @FXML
    private void handleAdd() {
        UiHelper.run(() -> {
            Room room = roomService.addRoom(roomIdField.getText(), roomTypeCombo.getValue(),
                    bedTypeCombo.getValue(), statusCombo.getValue());
            refreshTable();
            handleClearForm();
            UiHelper.showInfo("Room added", "Room " + room.getRoomId() + " (" + room.getRoomType()
                    + ", " + room.getBedType() + " bed) was added.");
        });
    }

    @FXML
    private void handleUpdate() {
        UiHelper.run(() -> {
            Room selected = requireSelection();
            // build a new object so the table's copy is untouched if validation fails
            Room changed = new Room(selected.getRoomId(), roomTypeCombo.getValue(),
                    bedTypeCombo.getValue(), statusCombo.getValue());
            roomService.updateRoom(changed);
            refreshTable();
            selectRoom(changed.getRoomId());
            UiHelper.showInfo("Room updated", "Room " + changed.getRoomId() + " was updated.");
        });
    }

    @FXML
    private void handleRemove() {
        UiHelper.run(() -> {
            Room selected = requireSelection();
            if (UiHelper.confirm("Remove room " + selected.getRoomId() + "?\n\n"
                    + "It will no longer appear in searches. Rooms with current or upcoming "
                    + "reservations cannot be removed.")) {
                roomService.removeRoom(selected.getRoomId());
                refreshTable();
                handleClearForm();
                UiHelper.showInfo("Room removed", "Room " + selected.getRoomId() + " was removed.");
            }
        });
    }

    /** Quick status buttons below the table; each button's userData holds the status name. */
    @FXML
    private void handleChangeStatus(ActionEvent event) {
        UiHelper.run(() -> {
            Room selected = requireSelection();
            RoomStatus status = RoomStatus.valueOf((String) ((Node) event.getSource()).getUserData());
            roomService.changeStatus(selected.getRoomId(), status);
            refreshTable();
            selectRoom(selected.getRoomId());
        });
    }

    @FXML
    private void handleFilter() {
        roomTable.setItems(FXCollections.observableArrayList(roomService.filterRooms(allRooms,
                filterTypeCombo.getValue(), filterStatusCombo.getValue(), filterBedCombo.getValue())));
    }

    @FXML
    private void handleClearFilter() {
        filterTypeCombo.setValue(null);
        filterStatusCombo.setValue(null);
        filterBedCombo.setValue(null);
        handleFilter();
    }

    @FXML
    private void handleClearForm() {
        roomTable.getSelectionModel().clearSelection();
        showInForm(null);
    }

    private void refreshTable() {
        allRooms = roomService.findAllRooms();
        handleFilter();
    }

    /** Fills the form with the selected room (edit mode) or resets it (add mode). */
    private void showInForm(Room room) {
        setEditMode(room != null);
        roomIdField.setText(room == null ? "" : room.getRoomId());
        roomTypeCombo.setValue(room == null ? null : room.getRoomType());
        bedTypeCombo.setValue(room == null ? null : room.getBedType());
        statusCombo.setValue(room == null ? RoomStatus.AVAILABLE : room.getStatus());
    }

    private void setEditMode(boolean editing) {
        formTitleLabel.setText(editing ? "Edit room" : "Add a room");
        roomIdField.setDisable(editing);           // the ID is the primary key and cannot change
        addButton.setVisible(!editing);
        addButton.setManaged(!editing);
        for (Button button : List.of(updateButton, removeButton)) {
            button.setVisible(editing);
            button.setManaged(editing);
        }
    }

    private void selectRoom(String roomId) {
        for (Room room : roomTable.getItems()) {
            if (room.getRoomId().equals(roomId)) {
                roomTable.getSelectionModel().select(room);
                return;
            }
        }
    }

    private Room requireSelection() {
        Room selected = roomTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            throw new ValidationException("Please select a room in the table first.");
        }
        return selected;
    }
}
