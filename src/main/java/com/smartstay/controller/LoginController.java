package com.smartstay.controller;

import com.smartstay.exception.DataAccessException;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Administrator;
import com.smartstay.service.AuthService;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Start screen: administrator sign-in or guest entry. */
public class LoginController {

    @FXML
    private TextField usernameField;
    @FXML
    private PasswordField passwordField;
    @FXML
    private Label errorLabel;

    private final AuthService authService = new AuthService();

    @FXML
    private void handleLogin() {
        try {
            Administrator admin = authService.login(usernameField.getText(), passwordField.getText());
            openMainWindow(admin);
        } catch (ValidationException | DataAccessException e) {
            // inline message keeps the user on the form instead of a pop-up
            errorLabel.setText(e.getMessage());
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
            passwordField.clear();
            passwordField.requestFocus();
        }
    }

    @FXML
    private void handleGuestEntry() {
        openMainWindow(null);
    }

    /** Swaps the scene's content to the main shell; admin == null means guest mode. */
    private void openMainWindow(Administrator admin) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main.fxml"));
            Parent root = loader.load();
            MainController mainController = loader.getController();
            usernameField.getScene().setRoot(root);
            mainController.setCurrentAdmin(admin);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load main.fxml", e);
        }
    }
}
