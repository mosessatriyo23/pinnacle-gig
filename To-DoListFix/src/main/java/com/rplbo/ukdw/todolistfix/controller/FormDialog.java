package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.value.ObservableValue;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Control;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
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
    private TextInputControl start;

    FormDialog(Window owner, String title, String subtitle, Node body) {
        this.body = body;
        dialog.setDialogPane(new DialogPane() {
            /** "Batal" di kiri dan tombol utama di kanan seperti dialog lain; urutan bawaan Windows kebalikannya. */
            @Override
            protected Node createButtonBar() {
                ButtonBar bar = (ButtonBar) super.createButtonBar();
                bar.setButtonOrder(ButtonBar.BUTTON_ORDER_NONE);
                return bar;
            }
        });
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
        showProblem("");
        pane.setContent(new VBox(6, body, message));
    }

    /** Kolom dengan label di atasnya. */
    static VBox field(String label, Control input) {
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

    void showProblem(String text) { show(text, "form-error"); }

    void showSuccess(String text) { show(text, "auth-success"); }

    private void show(String text, String style) {
        message.getStyleClass().removeAll("form-error", "auth-success", "field-hint");
        message.getStyleClass().add(style);
        message.setText(text);
        message.setVisible(!text.isEmpty());
        message.setManaged(!text.isEmpty());
        if (dialog.isShowing()) dialog.getDialogPane().getScene().getWindow().sizeToScene();
    }

    /** Kolom yang langsung bisa diketik, untuk dialog yang kolom awalnya sudah terisi. */
    void startAt(TextInputControl input) { start = input; }

    Window window() { return dialog.getDialogPane().getScene().getWindow(); }

    /**
     * Menampilkan dialog sampai {@code check} berhasil atau pengguna memilih Batal.
     *
     * @param action teks tombolnya, berupa kata kerja
     * @param check  memeriksa dan menjalankan aksinya; mengembalikan pesan kesalahan, atau null bila berhasil
     * @return true bila berhasil
     */
    boolean ask(String action, Callable<String> check) { return ask(new SimpleStringProperty(action), false, check, null, null); }

    /** Seperti {@link #ask}, untuk aksi yang tidak bisa dibatalkan: tombolnya merah dan tidak dijalankan dengan Enter. */
    boolean askDanger(String action, Callable<String> check) { return ask(new SimpleStringProperty(action), true, check, null, null); }

    /**
     * Seperti {@link #ask}, untuk aksi yang bisa lama. Setelah {@code check} berhasil, {@code work} berjalan di latar dan
     * dialognya terkunci sampai selesai. Bila gagal, isiannya tetap ada dan bisa dicoba lagi.
     *
     * @param busy teks selama {@code work} berjalan
     */
    boolean askWhile(ObservableValue<String> action, String busy, Callable<String> check, Callable<String> work) {
        return ask(action, false, check, busy, work);
    }

    private boolean ask(ObservableValue<String> action, boolean danger, Callable<String> check, String busy, Callable<String> work) {
        ButtonType cancel = new ButtonType("Batal", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType ok = new ButtonType(action.getValue(), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(cancel, ok);
        Button confirm = (Button) dialog.getDialogPane().lookupButton(ok);
        confirm.textProperty().bind(action);
        if (danger) {
            confirm.setDefaultButton(false);
            confirm.getStyleClass().add("btn-danger");
        }
        confirm.addEventFilter(ActionEvent.ACTION, e -> {
            String problem = attempt(check);
            if (problem == null && work == null) return;
            e.consume();
            if (problem == null) start(ok, busy, work);
            else showProblem(problem);
        });
        // Setelah tampil, JavaFX memindahkan fokus ke tombol utama; kolom pertama difokuskan sesudahnya.
        dialog.setOnShown(e -> Platform.runLater(() -> {
            if (start == null) {
                focusFirstField(body);
            } else {
                start.requestFocus();
                start.end();
            }
        }));
        return dialog.showAndWait().filter(ok::equals).isPresent();
    }

    private String attempt(Callable<String> action) {
        try {
            return action.call();
        } catch (Exception failure) {
            AppLog.error("Dialog \"" + dialog.getTitle() + "\" gagal", failure);
            return "Data aplikasi tidak bisa dibaca atau disimpan. Coba lagi." + AppLog.locationHint();
        }
    }

    private void start(ButtonType ok, String busy, Callable<String> work) {
        show(busy, "field-hint");
        lock(true);
        Thread worker = new Thread(() -> {
            String problem = attempt(work);
            Platform.runLater(() -> {
                lock(false);
                if (problem == null) dialog.setResult(ok); // sekaligus menutup dialog
                else showProblem(problem);
            });
        }, "pinnacle-dialog");
        worker.setDaemon(true);
        worker.start();
    }

    /** Selama aksinya berjalan, isian tidak bisa diubah dan dialog tidak bisa ditutup. */
    private void lock(boolean locked) {
        body.setDisable(locked);
        dialog.getDialogPane().getButtonTypes().forEach(b -> dialog.getDialogPane().lookupButton(b).setDisable(locked));
        dialog.setOnCloseRequest(locked ? Event::consume : null);
    }

    private static boolean focusFirstField(Node node) {
        if (node instanceof TextField) {
            node.requestFocus();
            return true;
        }
        if (node instanceof Region r) {
            for (Node child : r.getChildrenUnmodifiable()) if (focusFirstField(child)) return true;
        }
        return false;
    }
}
