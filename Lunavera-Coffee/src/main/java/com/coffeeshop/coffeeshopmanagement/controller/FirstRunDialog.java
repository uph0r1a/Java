package com.coffeeshop.coffeeshopmanagement.controller;

import com.coffeeshop.coffeeshopmanagement.util.PasswordReveal;
import com.coffeeshop.coffeeshopmanagement.util.I18n;
import com.coffeeshop.coffeeshopmanagement.service.DatabaseInfo;
import com.coffeeshop.coffeeshopmanagement.dao.DataAccessException;
import com.coffeeshop.coffeeshopmanagement.model.Employee;
import com.coffeeshop.coffeeshopmanagement.model.Role;
import com.coffeeshop.coffeeshopmanagement.service.AccountService;
import com.coffeeshop.coffeeshopmanagement.util.AlertUtil;
import com.coffeeshop.coffeeshopmanagement.util.DataPaths;
import com.coffeeshop.coffeeshopmanagement.util.TextLengthLimiter;
import com.coffeeshop.coffeeshopmanagement.util.ValidationUtil;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import java.io.IOException;
import java.io.InputStream;

import java.time.LocalDate;

/**
 * The very first start (TODO 2A.5): there is no built-in administrator any more, so the owner chooses the name and the
 * password of the first one here. Nothing else can be done until it exists; "Thoát" closes the program (for example when
 * the shop already has data and the program was simply started from the wrong folder).
 */
public final class FirstRunDialog {

    private FirstRunDialog() {}

    /** Shows the dialog until an administrator has been created. Returns false when the owner chose to exit. */
    public static boolean run() {
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle(I18n.t("firstrun.title"));
        AlertUtil.configure(dialog);
        ButtonType createType = new ButtonType(I18n.t("firstrun.create"), ButtonData.OK_DONE);
        // OTHER, not CANCEL_CLOSE: Esc and the window's X must not silently skip the setup.
        ButtonType exitType = new ButtonType(I18n.t("common.exit"), ButtonData.OTHER);
        dialog.getDialogPane().getButtonTypes().addAll(createType, exitType);
        AlertUtil.setDefaultButton(dialog, createType);

        DialogPane pane = dialog.getDialogPane();
        pane.getStyleClass().add("firstrun-pane");
        pane.setPrefWidth(560);

        // The head of the page: the logo, a welcome and one short sentence. The long text about the data folder is a quiet note
        // under the form: it matters only to a shop that has used the program before.
        Label welcome = new Label(I18n.t("firstrun.welcome"));
        welcome.getStyleClass().add("firstrun-title");
        Label lead = new Label(I18n.t("firstrun.lead"));
        lead.getStyleClass().add("firstrun-lead");
        lead.setWrapText(true);
        VBox titles = new VBox(4, welcome, lead);
        titles.setAlignment(Pos.CENTER_LEFT);
        HBox header = new HBox(16);
        header.setAlignment(Pos.CENTER_LEFT);
        ImageView logo = logo();
        if (logo != null) header.getChildren().add(logo);
        header.getChildren().add(titles);

        TextField nameField = new TextField();
        nameField.setPromptText(I18n.t("firstrun.name.prompt"));
        nameField.getStyleClass().add("firstrun-field");
        TextLengthLimiter.limit(nameField, TextLengthLimiter.NAME_MAX);
        TextField userField = new TextField("admin");
        userField.getStyleClass().add("firstrun-field");
        TextLengthLimiter.limit(userField, TextLengthLimiter.USERNAME_MAX);
        PasswordField passwordField = new PasswordField();
        TextLengthLimiter.limit(passwordField, TextLengthLimiter.PASSWORD_MAX);
        PasswordField confirmField = new PasswordField();
        TextLengthLimiter.limit(confirmField, TextLengthLimiter.PASSWORD_MAX);

        GridPane grid = new GridPane();
        grid.getStyleClass().add("firstrun-form");
        grid.setHgap(14);
        grid.setVgap(12);
        grid.addRow(0, formLabel(I18n.t("accounts.label.fullname")), nameField);
        grid.addRow(1, formLabel(I18n.t("accounts.label.username")), userField);
        grid.addRow(2, formLabel(I18n.t("accounts.label.password")), PasswordReveal.boxed(passwordField));
        grid.addRow(3, formLabel(I18n.t("password.label.confirm")), PasswordReveal.boxed(confirmField));
        for (javafx.scene.Node cell : grid.getChildren()) {
            if (GridPane.getColumnIndex(cell) != null && GridPane.getColumnIndex(cell) == 1) {
                GridPane.setHgrow(cell, javafx.scene.layout.Priority.ALWAYS);
            }
        }
        Label capsLock = com.coffeeshop.coffeeshopmanagement.util.CapsLockWarning.newLabel(); // TODO 5.26
        com.coffeeshop.coffeeshopmanagement.util.CapsLockWarning.install(capsLock, userField, passwordField, confirmField);

        Label note = new Label(I18n.t("firstrun.intro", DataPaths.dataDir()));
        note.getStyleClass().add("firstrun-note");
        note.setWrapText(true);

        VBox content = new VBox(18, header, grid, capsLock, note);
        content.setPadding(new Insets(24, 28, 8, 28));
        pane.setContent(content);

        boolean[] created = {false};
        pane.lookupButton(createType).addEventFilter(ActionEvent.ACTION, event -> {
            String problem = problemWith(nameField.getText(), userField.getText(), passwordField.getText(), confirmField.getText());
            if (problem != null) {
                AlertUtil.warning(I18n.t("firstrun.invalid.title"), problem);
                event.consume();
                return;
            }
            try {
                Employee owner = new Employee();
                owner.setFullName(nameField.getText().trim());
                owner.setPosition("Chủ quán");
                owner.setHireDate(com.coffeeshop.coffeeshopmanagement.util.AppClock.today());
                new AccountService().createFirstAdmin(new AccountService.Form(
                        userField.getText().trim(), passwordField.getText(), Role.ADMIN, true, owner));
                created[0] = true;
            } catch (DataAccessException e) {
                AlertUtil.error(I18n.t("firstrun.fail.title"), e.getMessage());
                event.consume();
            }
        });
        dialog.showAndWait();
        if (created[0]) {
            try {
                com.coffeeshop.coffeeshopmanagement.config.AppFlags.mark(com.coffeeshop.coffeeshopmanagement.config.AppFlags.SETUP_PENDING); // TODO 4.15
            } catch (RuntimeException e) {
                // the setup window is a convenience; the owner can still do all of it from the dashboard
            }
            AlertUtil.info(I18n.t("firstrun.done.title"), I18n.t("firstrun.done.message"));
        }
        return created[0];
    }

    static Label formLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("firstrun-label");
        return label;
    }

    /** The logo of the login screen, or null when it cannot be read (the page then simply has no picture). */
    static ImageView logo() {
        try (InputStream in = FirstRunDialog.class.getResourceAsStream("/images/LunaveraLogo.png")) {
            if (in == null) return null;
            ImageView view = new ImageView(new Image(in));
            view.setFitWidth(64);
            view.setFitHeight(64);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            return view;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The first thing wrong with what was typed, or null. Kept separate so it can be tested without a window. */
    static String problemWith(String fullName, String username, String password, String confirm) {
        if (ValidationUtil.isBlank(fullName)) return I18n.t("firstrun.val.name");
        String name = username == null ? "" : username.trim();
        if (!ValidationUtil.isValidUsername(name)) {
            return I18n.t("firstrun.val.username");
        }
        if (password == null || !ValidationUtil.isValidPassword(password)
                || ValidationUtil.containsUsername(password, name)
                || DatabaseInfo.isFactoryAdminPassword(password)) {
            return I18n.t("password.problem.weak");
        }
        if (!password.equals(confirm)) return I18n.t("password.mismatch.message");
        return null;
    }
}
