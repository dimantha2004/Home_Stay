package com.smartstay.controller;

import com.smartstay.SmartStayApp;
import com.smartstay.billing.DiscountStrategy;
import com.smartstay.model.Guest;
import com.smartstay.model.Invoice;
import com.smartstay.model.Reservation;
import com.smartstay.model.Room;
import com.smartstay.model.RoomType;
import com.smartstay.util.UiHelper;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;

/** Detailed invoice dialog showing every item the brief requires. */
public class InvoiceController {

    @FXML
    private Label invoiceMetaLabel;
    @FXML
    private Label statusBanner;
    @FXML
    private Label guestDetailsLabel;
    @FXML
    private Label roomDetailsLabel;
    @FXML
    private Label stayDetailsLabel;
    @FXML
    private GridPane breakdownGrid;
    @FXML
    private Label finalCaptionLabel;
    @FXML
    private Label finalAmountLabel;

    /** Opens the invoice of a reservation in a modal window. */
    public static void showDialog(Reservation reservation) {
        try {
            FXMLLoader loader = new FXMLLoader(InvoiceController.class.getResource("/fxml/invoice.fxml"));
            Parent root = loader.load();
            InvoiceController controller = loader.getController();
            controller.setReservation(reservation);
            Scene scene = new Scene(root);
            scene.getStylesheets().add(
                    InvoiceController.class.getResource(SmartStayApp.STYLESHEET).toExternalForm());
            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle("Invoice - Booking #" + reservation.getBookingId());
            stage.setScene(scene);
            stage.showAndWait();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load invoice.fxml", e);
        }
    }

    public void setReservation(Reservation reservation) {
        Invoice invoice = reservation.getInvoice();
        Guest guest = reservation.getGuest();
        Room room = reservation.getRoom();
        RoomType type = room.getRoomType();

        invoiceMetaLabel.setText("Invoice #" + invoice.getInvoiceId() + "  ·  Booking #"
                + reservation.getBookingId() + "\nIssued " + UiHelper.formatDateTime(invoice.getGeneratedAt()));
        boolean cancelled = !reservation.isActive();
        statusBanner.setVisible(cancelled);
        statusBanner.setManaged(cancelled);
        statusBanner.setText("CANCELLED — this invoice is void and the booking advance is refundable.");

        guestDetailsLabel.setText(guest.getFullName() + "\nNIC/Passport: " + guest.getNicPassport()
                + "\nContact: " + guest.getContactNumber() + "\nEmail: " + guest.getEmail());
        roomDetailsLabel.setText("Room ID: " + room.getRoomId() + "\nRoom type: " + type.getDisplayName()
                + "\nBed type: " + room.getBedType() + "\nDaily rate: " + UiHelper.formatMoney(invoice.getDailyRate())
                + "\nBreakfast: " + (type.hasComplimentaryBreakfast() ? "Complimentary" : "Not included"));
        stayDetailsLabel.setText("Check-in: " + UiHelper.formatDate(reservation.getCheckIn())
                + "\nCheck-out: " + UiHelper.formatDate(reservation.getCheckOut())
                + "\nNights: " + invoice.getNights() + "\nGuests: " + reservation.getNumberOfGuests()
                + " (" + type.getBaseCapacity() + " included)");

        // The five steps of the brief's "Final bill calculation", in order
        int row = 0;
        addLine(row++, "1. Base room charge", UiHelper.formatMoney(invoice.getDailyRate()) + " × "
                + invoice.getNights() + " night(s)", invoice.getBaseCharge(), false);
        addLine(row++, "2. Extra guest charges", invoice.getExtraGuests() + " extra guest(s) × "
                + invoice.getNights() + " night(s)", invoice.getExtraGuestCharge(), false);
        addLine(row++, "3. Discount", DiscountStrategy.forNights(invoice.getNights()).getDescription(),
                invoice.getDiscount().negate(), false);
        addLine(row++, "Subtotal", "", invoice.getSubtotal(), true);
        addLine(row++, "4. Tax", UiHelper.formatPercent(invoice.getTaxRate()) + " (" + type.getDisplayName()
                + ")", invoice.getTax(), false);
        addLine(row++, "Total charges", "", invoice.getTotalBeforeAdvance(), true);
        addLine(row, "5. Less booking advance", "Refundable advance paid at reservation",
                invoice.getAdvance().negate(), false);

        if (cancelled) {
            finalCaptionLabel.setText("Booking cancelled — nothing payable; advance to refund");
            finalAmountLabel.setText(UiHelper.formatMoney(invoice.getAdvance()));
        } else if (invoice.isRefundDue()) {
            finalCaptionLabel.setText("Refund due to guest");
            finalAmountLabel.setText(UiHelper.formatMoney(invoice.getFinalAmount().negate()));
        } else {
            finalCaptionLabel.setText("Final amount payable");
            finalAmountLabel.setText(UiHelper.formatMoney(invoice.getFinalAmount()));
        }
    }

    @FXML
    private void handleClose() {
        ((Stage) finalAmountLabel.getScene().getWindow()).close();
    }

    private void addLine(int row, String item, String detail, BigDecimal amount, boolean emphasised) {
        Label itemLabel = new Label(item);
        Label detailLabel = new Label(detail);
        Label amountLabel = new Label(UiHelper.formatMoney(amount));
        detailLabel.getStyleClass().add("hint");
        if (emphasised) {
            itemLabel.getStyleClass().add("invoice-emphasis");
            amountLabel.getStyleClass().add("invoice-emphasis");
        }
        breakdownGrid.addRow(row, itemLabel, detailLabel, amountLabel);
    }
}
