package com.smartstay.util;

import com.smartstay.SmartStayApp;
import com.smartstay.config.BookingPolicy;
import com.smartstay.exception.DataAccessException;
import com.smartstay.exception.ValidationException;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.Region;
import javafx.util.converter.LocalDateStringConverter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Function;

/** Reusable UI helpers shared by all controllers (dialogs, formatting, tables, date pickers). */
public final class UiHelper {

    private static final PseudoClass PROMPT = PseudoClass.getPseudoClass("prompt");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter INPUT_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

    private UiHelper() {
    }

    public static void showError(String message) {
        Alert alert = createAlert(Alert.AlertType.ERROR, "Action not completed", message);
        alert.showAndWait();
    }

    public static void showInfo(String title, String message) {
        Alert alert = createAlert(Alert.AlertType.INFORMATION, title, message);
        alert.showAndWait();
    }

    /** Yes/No confirmation for destructive or chargeable actions. Returns true on Yes. */
    public static boolean confirm(String message) {
        Alert alert = createAlert(Alert.AlertType.CONFIRMATION, "Please confirm", message);
        alert.getButtonTypes().setAll(ButtonType.YES, ButtonType.NO);
        return alert.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    /** Runs a UI action and turns expected failures into friendly dialogs. */
    public static void run(Runnable action) {
        try {
            action.run();
        } catch (ValidationException e) {
            showError(e.getMessage());
        } catch (DataAccessException e) {
            showError("A database error occurred, so nothing was changed.\n\n" + e.getMessage());
        }
    }

    /** "LKR 63,382.40" - always two decimals, thousands separators. */
    public static String formatMoney(BigDecimal amount) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return "LKR " + format.format(amount);
    }

    /** 0.1200 -> "12%". */
    public static String formatPercent(BigDecimal rate) {
        return rate.movePointRight(2).stripTrailingZeros().toPlainString() + "%";
    }

    public static String formatDate(LocalDate date) {
        return date.format(DATE_FORMAT);
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return dateTime.format(DATE_TIME_FORMAT);
    }

    /** Adds a read-only text column to a table and returns it. */
    public static <T> TableColumn<T, String> addColumn(TableView<T> table, String title, Function<T, String> getter) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(getter.apply(cell.getValue())));
        table.getColumns().add(column);
        return column;
    }

    /** Guides the user to valid dates by disabling impossible check-in and check-out days. */
    public static void configureStayPickers(DatePicker checkInPicker, DatePicker checkOutPicker) {
        applyDateFormat(checkInPicker);
        applyDateFormat(checkOutPicker);
        LocalDate earliestCheckIn = LocalDate.now().plusDays(BookingPolicy.MIN_DAYS_IN_ADVANCE);
        checkInPicker.setDayCellFactory(picker -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setDisable(empty || date.isBefore(earliestCheckIn));
            }
        });
        checkOutPicker.setDayCellFactory(picker -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                LocalDate checkIn = checkInPicker.getValue();
                LocalDate firstAllowed = checkIn != null ? checkIn.plusDays(1) : earliestCheckIn.plusDays(1);
                setDisable(empty || date.isBefore(firstAllowed));
            }
        });
        checkInPicker.valueProperty().addListener((observable, oldValue, newCheckIn) -> {
            LocalDate checkOut = checkOutPicker.getValue();
            if (newCheckIn != null && (checkOut == null || !checkOut.isAfter(newCheckIn))) {
                checkOutPicker.setValue(newCheckIn.plusDays(1));
            }
        });
    }

    /** Day/month/year entry and display (Sri Lankan convention) instead of the OS locale default. */
    public static void applyDateFormat(DatePicker picker) {
        picker.setConverter(new LocalDateStringConverter(INPUT_DATE_FORMAT, INPUT_DATE_FORMAT));
        picker.setPromptText("dd/mm/yyyy");
    }

    /** Works around a JavaFX quirk: once a ComboBox value is set back to null its prompt text disappears. */
    public static <T> void keepPromptText(ComboBox<T> comboBox) {
        comboBox.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                boolean showPrompt = empty || item == null;
                setText(showPrompt ? comboBox.getPromptText() : item.toString());
                pseudoClassStateChanged(PROMPT, showPrompt);
            }
        });
    }

    private static Alert createAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type, message);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.getDialogPane().getStylesheets().add(
                UiHelper.class.getResource(SmartStayApp.STYLESHEET).toExternalForm());
        alert.getDialogPane().setMinWidth(420);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);   // grow to fit long messages instead of "..."
        return alert;
    }
}
