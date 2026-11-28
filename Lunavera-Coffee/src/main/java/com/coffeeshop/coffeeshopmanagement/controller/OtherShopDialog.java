package com.coffeeshop.coffeeshopmanagement.controller;

import com.coffeeshop.coffeeshopmanagement.util.AlertUtil;
import com.coffeeshop.coffeeshopmanagement.util.I18n;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.nio.file.Path;

/**
 * The question asked when the program is started in an empty folder while this computer has used a shop from another folder: make a
 * new, empty shop here, or close and go back to the old one. It is the only protection against a second shop made by mistake (the
 * start-up error box that used to come first was taken away, session 291), so it names both folders and says what "yes" does.
 *
 * <p>It looks like the first-run page that follows it ({@link FirstRunDialog}) and uses the same {@code firstrun-*} rules of
 * {@code app.css}. "No", Esc and the window's X all close the program: nothing is made unless the owner presses the green button.
 */
public final class OtherShopDialog {

    private OtherShopDialog() {
    }

    /** Asks the question; true only when the owner chose to create the new shop here. */
    public static boolean ask(Path oldShop, Path thisFolder) {
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle(I18n.t("app.othershop.title"));
        AlertUtil.configure(dialog);
        ButtonType yes = new ButtonType(I18n.t("app.othershop.yes"), ButtonData.OK_DONE);
        ButtonType no = new ButtonType(I18n.t("app.othershop.no"), ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(yes, no);
        // Enter presses the green button and makes the new shop: nothing is lost by that (the old data stays where it is), while Esc
        // and the window's X reach "No" and close the program.
        AlertUtil.setDefaultButton(dialog, yes);
        dialog.setResultConverter(type -> type == yes);

        DialogPane pane = dialog.getDialogPane();
        pane.getStyleClass().add("firstrun-pane");
        pane.setPrefWidth(560);
        pane.setContent(content(oldShop, thisFolder));
        return Boolean.TRUE.equals(dialog.showAndWait().orElse(false));
    }

    /** The page itself, without a window around it (so a test or a picture can build it). */
    static VBox content(Path oldShop, Path thisFolder) {
        Label heading = new Label(I18n.t("app.othershop.title"));
        heading.getStyleClass().add("firstrun-title");
        heading.setWrapText(true);
        Label lead = new Label(I18n.t("app.othershop.lead"));
        lead.getStyleClass().add("firstrun-lead");
        lead.setWrapText(true);
        VBox titles = new VBox(4, heading, lead);
        titles.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titles, Priority.ALWAYS);
        HBox header = new HBox(16);
        header.setAlignment(Pos.CENTER_LEFT);
        ImageView logo = FirstRunDialog.logo();
        if (logo != null) header.getChildren().add(logo);
        header.getChildren().add(titles);

        GridPane folders = new GridPane();
        folders.getStyleClass().add("firstrun-form");
        folders.setHgap(14);
        folders.setVgap(12);
        Label oldPath = path(oldShop);
        Label newPath = path(thisFolder);
        folders.addRow(0, FirstRunDialog.formLabel(I18n.t("app.othershop.old")), oldPath);
        folders.addRow(1, FirstRunDialog.formLabel(I18n.t("app.othershop.new")), newPath);
        GridPane.setHgrow(oldPath, Priority.ALWAYS);
        GridPane.setHgrow(newPath, Priority.ALWAYS);

        Label note = new Label(I18n.t("app.othershop.note"));
        note.getStyleClass().add("firstrun-lead");
        note.setWrapText(true);

        VBox content = new VBox(18, header, folders, note);
        content.setPadding(new Insets(24, 28, 12, 28));
        return content;
    }

    private static Label path(Path folder) {
        Label label = new Label(String.valueOf(folder));
        label.getStyleClass().add("firstrun-note");
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }
}
