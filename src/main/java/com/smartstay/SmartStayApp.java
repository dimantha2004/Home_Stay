package com.smartstay;

import com.smartstay.config.DatabaseConnection;
import com.smartstay.exception.DataAccessException;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

/** JavaFX application: checks the database, then shows the login screen. */
public class SmartStayApp extends Application {

    public static final String STYLESHEET = "/css/smartstay.css";

    @Override
    public void start(Stage primaryStage) throws IOException {
        if (!isDatabaseReachable()) {
            return; // an error dialog has been shown and the app is closing
        }
        Parent root = FXMLLoader.load(getClass().getResource("/fxml/login.fxml"));
        Scene scene = new Scene(root, 1100, 700);
        scene.getStylesheets().add(getClass().getResource(STYLESHEET).toExternalForm());
        primaryStage.setTitle("SmartStay Hotel Booking System");
        primaryStage.setMinWidth(1000);
        primaryStage.setMinHeight(650);
        primaryStage.setScene(scene);
        primaryStage.setMaximized(true);   // tables need the width; min size keeps small screens usable
        primaryStage.show();
    }

    /** Fails fast with a clear message instead of crashing later on the first query. */
    private boolean isDatabaseReachable() {
        try (Connection connection = DatabaseConnection.getInstance().getConnection()) {
            return connection.isValid(3);
        } catch (DataAccessException | SQLException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, e.getMessage());
            alert.setHeaderText("Database unavailable");
            alert.showAndWait();
            Platform.exit();
            return false;
        }
    }
}
