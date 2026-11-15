package com.smartstay.controller;

import com.smartstay.model.Guest;
import com.smartstay.service.GuestService;
import com.smartstay.util.UiHelper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** Guest registration (everyone) and guest-record search. */
public class GuestController {

    @FXML
    private TextField nicPassportField;
    @FXML
    private TextField fullNameField;
    @FXML
    private TextField contactNumberField;
    @FXML
    private TextField emailField;
    @FXML
    private TextField searchField;
    @FXML
    private VBox guestListPane;
    @FXML
    private TableView<Guest> guestTable;

    private final GuestService guestService = new GuestService();

    @FXML
    private void initialize() {
        UiHelper.addColumn(guestTable, "NIC / Passport", Guest::getNicPassport);
        UiHelper.addColumn(guestTable, "Full name", Guest::getFullName);
        UiHelper.addColumn(guestTable, "Contact number", Guest::getContactNumber);
        UiHelper.addColumn(guestTable, "Email", Guest::getEmail);
        guestTable.setPlaceholder(new Label("No guests match your search."));
        guestTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    /** Called by the main controller after loading: shows the guest list to administrators only. */
    public void setAdminMode(boolean admin) {
        guestListPane.setVisible(admin);
        guestListPane.setManaged(admin);
        if (admin) {
            handleSearch();
        }
    }

    @FXML
    private void handleRegister() {
        UiHelper.run(() -> {
            Guest guest = guestService.register(nicPassportField.getText(), fullNameField.getText(),
                    contactNumberField.getText(), emailField.getText());
            clearForm();
            if (guestListPane.isVisible()) {
                handleSearch();
            }
            UiHelper.showInfo("Guest registered", guest.getFullName() + " is now registered.\n\n"
                    + "Use NIC/Passport " + guest.getNicPassport() + " when booking a room.");
        });
    }

    @FXML
    private void handleSearch() {
        UiHelper.run(() -> guestTable.setItems(
                FXCollections.observableArrayList(guestService.search(searchField.getText()))));
    }

    @FXML
    private void clearForm() {
        for (TextField field : new TextField[]{nicPassportField, fullNameField, contactNumberField, emailField}) {
            field.clear();
        }
        nicPassportField.requestFocus();
    }
}
