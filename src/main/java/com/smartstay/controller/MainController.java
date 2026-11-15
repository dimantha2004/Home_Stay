package com.smartstay.controller;

import com.smartstay.model.Administrator;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/** Application shell: sidebar navigation on the left, the selected screen in the centre. */
public class MainController {

    private static final String ACTIVE_STYLE = "nav-button-active";

    @FXML
    private StackPane contentArea;
    @FXML
    private VBox adminMenu;
    @FXML
    private Label userLabel;
    @FXML
    private Button dashboardButton;
    @FXML
    private Button roomsButton;
    @FXML
    private Button guestsButton;
    @FXML
    private Button bookingButton;
    @FXML
    private Button reservationsButton;
    @FXML
    private Button logoutButton;

    private Administrator currentAdmin;

    /** Configures the menu for an administrator, or for guest mode when admin is null. */
    public void setCurrentAdmin(Administrator admin) {
        this.currentAdmin = admin;
        boolean isAdmin = admin != null;
        adminMenu.setVisible(isAdmin);
        adminMenu.setManaged(isAdmin);
        userLabel.setText(isAdmin ? admin.getFullName() + "\n" + admin.getRole() : "Guest access");
        guestsButton.setText(isAdmin ? "Guests" : "Register");
        logoutButton.setText(isAdmin ? "Sign out" : "Exit guest mode");
        if (isAdmin) {
            showDashboard();
        } else {
            showBooking();
        }
    }

    @FXML
    private void showDashboard() {
        loadView("dashboard.fxml", dashboardButton);
    }

    @FXML
    private void showRooms() {
        loadView("rooms.fxml", roomsButton);
    }

    @FXML
    private void showGuests() {
        GuestController controller = loadView("guests.fxml", guestsButton);
        controller.setAdminMode(currentAdmin != null); // guest list is visible to administrators only
    }

    @FXML
    private void showBooking() {
        loadView("booking.fxml", bookingButton);
    }

    @FXML
    private void showReservations() {
        loadView("reservations.fxml", reservationsButton);
    }

    @FXML
    private void logout() {
        try {
            Parent login = FXMLLoader.load(getClass().getResource("/fxml/login.fxml"));
            contentArea.getScene().setRoot(login);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load login.fxml", e);
        }
    }

    /** Loads an FXML screen into the content area, highlights its menu button and returns its controller. */
    private <C> C loadView(String fxmlFile, Button navButton) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/" + fxmlFile));
            Parent view = loader.load();
            contentArea.getChildren().setAll(view);
            for (Button button : List.of(dashboardButton, roomsButton, guestsButton, bookingButton, reservationsButton)) {
                button.getStyleClass().remove(ACTIVE_STYLE);
            }
            navButton.getStyleClass().add(ACTIVE_STYLE);
            return loader.getController();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load " + fxmlFile, e);
        }
    }
}
