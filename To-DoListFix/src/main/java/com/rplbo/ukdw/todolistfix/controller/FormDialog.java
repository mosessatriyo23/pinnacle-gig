package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.concurrent.Callable;

/** Dialog berisi kolom isian. Selama isiannya salah dialog tetap terbuka, supaya tidak ada ketikan yang hilang. */
final class FormDialog {

    private static final double WIDTH = 420;

    private final Dialog<ButtonType> dialog = new Dialog<>();
    private final Label message = new Label();
    private final Node body;

    FormDialog(Window owner, String title, String subtitle, Node body) {
        this.body = body;
        dialog.initOwner(owner);
        dialog.setTitle(title);
        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(ToDoListApplication.class.getResource("/com/rplbo/ukdw/css/styles.css").toExternalForm());
        pane.getStyleClass().add("pin-dialog");
        Label head = new Label(title);
        head.getStyleClass().add("card-title");
        Label sub = new Label(subtitle);
        sub.setWrapText(true);
        sub.setMinHeight(Region.USE_PREF_SIZE);
        sub.getStyleClass().add("field-hint");
        VBox header = new VBox(3, head, sub);
        header.setPadding(new Insets(18, 20, 4, 20));
        header.setPrefWidth(WIDTH);
        pane.setHeader(header);
        message.setWrapText(true);
        message.setMinHeight(Region.USE_PREF_SIZE);
        message.setPrefWidth(WIDTH);
        message.setPadding(new Insets(0, 20, 0, 20));
        message.setId("formMessage");
        show("", false);
        pane.setContent(new VBox(6, body, message));
    }

    /** Kolom dengan label di atasnya. */
    static VBox field(String label, PasswordField input) {
        Label name = new Label(label);
        name.getStyleClass().add("field-label");
        name.setLabelFor(input);
        VBox group = new VBox(name, input);
        group.getStyleClass().add("form-group");
        return group;
    }

    static VBox body(Node... nodes) {
        VBox box = new VBox(10, nodes);
        box.setPadding(new Insets(12, 20, 6, 20));
        return box;
    }

    void showProblem(String text) { show(text, false); }

    void showSuccess(String text) { show(text, true); }

    private void show(String text, boolean success) {
        message.getStyleClass().removeAll("form-error", "auth-success");
        message.getStyleClass().add(success ? "auth-success" : "form-error");
        message.setText(text);
        message.setVisible(!text.isEmpty());
        message.setManaged(!text.isEmpty());
        if (dialog.isShowing()) dialog.getDialogPane().getScene().getWindow().sizeToScene();
    }

    Window window() { return dialog.getDialogPane().getScene().getWindow(); }

    /**
     * Menampilkan dialog sampai {@code check} berhasil atau pengguna memilih Batal.
     *
     * @param action teks tombolnya, berupa kata kerja
     * @param check  memeriksa dan menjalankan aksinya; mengembalikan pesan kesalahan, atau null bila berhasil
     * @return true bila berhasil
     */
    boolean ask(String action, Callable<String> check) { return ask(action, false, check); }

    /** Seperti {@link #ask}, untuk aksi yang tidak bisa dibatalkan: tombolnya merah dan tidak dijalankan dengan Enter. */
    boolean askDanger(String action, Callable<String> check) { return ask(action, true, check); }

    private boolean ask(String action, boolean danger, Callable<String> check) {
        ButtonType cancel = new ButtonType("Batal", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType ok = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(cancel, ok);
        Button confirm = (Button) dialog.getDialogPane().lookupButton(ok);
        if (danger) {
            confirm.setDefaultButton(false);
            confirm.getStyleClass().add("btn-danger");
        }
        confirm.addEventFilter(ActionEvent.ACTION, e -> {
            String problem;
            try {
                problem = check.call();
            } catch (Exception failure) {
                AppLog.error("Dialog \"" + dialog.getTitle() + "\" gagal", failure);
                problem = "Data aplikasi tidak bisa dibaca atau disimpan. Coba lagi." + AppLog.locationHint();
            }
            if (problem == null) return;
            e.consume();
            showProblem(problem);
        });
        // Setelah tampil, JavaFX memindahkan fokus ke tombol utama; kolom pertama difokuskan sesudahnya.
        dialog.setOnShown(e -> Platform.runLater(() -> focusFirstField(body)));
        return dialog.showAndWait().filter(ok::equals).isPresent();
    }

    private static boolean focusFirstField(Node node) {
        if (node instanceof PasswordField) {
            node.requestFocus();
            return true;
        }
        if (node instanceof Region r) {
            for (Node child : r.getChildrenUnmodifiable()) if (focusFirstField(child)) return true;
        }
        return false;
    }
}
