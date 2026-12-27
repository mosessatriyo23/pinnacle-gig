package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.controller.AccountController;
import javafx.event.Event;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;

/**
 * Perlengkapan bersama untuk setiap layar, dipasang saat root layar diganti:
 * <ul>
 *   <li>elemen yang hanya punya handler klik mouse (item sidebar, tombol ikon) bisa dijangkau
 *       dengan Tab dan dijalankan dengan Enter/Spasi, lengkap dengan nama untuk pembaca layar;</li>
 *   <li>kartu nama pengguna di sidebar membuka halaman akun;</li>
 *   <li>tombol minimize di topbar layar aplikasi (jendelanya tanpa bingkai Windows).</li>
 * </ul>
 */
public final class ShellChrome {

    private static final String DONE = "pinnacle.chrome";
    private static final String MINIMIZE_ICON = "M5 12h14";

    private ShellChrome() {}

    static void decorate(Parent root, Stage stage) {
        if (root == null || root.getProperties().containsKey(DONE)) return;
        root.getProperties().put(DONE, Boolean.TRUE);
        Node account = root.lookup(".user-card");
        if (account != null) makeClickable(account, "Akun dan privasi", AccountController::open);
        makeKeyboardReachable(root);
        if (root.getStyleClass().contains("app-shell")) addMinimizeButton(root, stage);
    }

    /** Untuk baris atau sel yang dibuat lewat kode: bisa diklik, dijangkau dengan Tab, dan punya nama untuk pembaca layar. */
    public static void makeClickable(Node node, String name, Runnable action) {
        node.setOnMouseClicked(e -> action.run());
        node.setAccessibleText(name);
        makeKeyboardReachable(node);
    }

    private static void makeKeyboardReachable(Node node) {
        // Yang sudah ditandai dilewati supaya Enter tidak menjalankannya dua kali.
        if (!(node instanceof Control) && node.getOnMouseClicked() != null && !node.getStyleClass().contains("kbd-target")) {
            node.setFocusTraversable(true);
            node.setAccessibleRole(AccessibleRole.BUTTON);
            if (node.getAccessibleText() == null) node.setAccessibleText(nameOf(node));
            node.getStyleClass().add("kbd-target");
            node.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                    e.consume();
                    Event.fireEvent(node, new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                            false, false, false, false, true, false, false, true, false, false, null));
                }
            });
        }
        if (node instanceof ButtonBase b && (b.getText() == null || b.getText().isBlank()) && b.getAccessibleText() == null) {
            b.setAccessibleText(nameOf(b));
        }
        if (node instanceof ScrollPane scroll) {
            // Isi ScrollPane baru menjadi anaknya setelah tampilan dibuat, jadi telusuri langsung.
            if (scroll.getContent() != null) makeKeyboardReachable(scroll.getContent());
        } else if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) makeKeyboardReachable(child);
        }
    }

    /** Nama untuk pembaca layar: teks label pertama di dalamnya, tooltip, atau id elemen. */
    private static String nameOf(Node node) {
        Label label = firstLabel(node);
        if (label != null && label.getText() != null && !label.getText().isBlank()) return label.getText();
        if (node instanceof Control c && c.getTooltip() != null) return c.getTooltip().getText();
        String id = node.getId();
        if (id == null) return null;
        return switch (id) {
            case "searchImg" -> "Cari tugas";
            case "btnAddSemuaTugas" -> "Tambah tugas";
            case "btnAddKategori" -> "Tambah proyek";
            default -> id.replaceFirst("^(btn|lbl|img)", "");
        };
    }

    private static Label firstLabel(Node node) {
        if (node instanceof Label l) return l;
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                Label found = firstLabel(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void addMinimizeButton(Parent root, Stage stage) {
        Node clock = root.lookup(".clock-pill");
        if (clock == null || !(clock.getParent() instanceof Pane bar)) return;
        SVGPath icon = new SVGPath();
        icon.setContent(MINIMIZE_ICON);
        icon.getStyleClass().add("window-btn-icon");
        Button minimize = new Button();
        minimize.setGraphic(icon);
        minimize.getStyleClass().add("window-btn");
        minimize.setTooltip(new Tooltip("Minimalkan"));
        minimize.setAccessibleText("Minimalkan jendela");
        minimize.setMnemonicParsing(false);
        minimize.setOnAction(e -> stage.setIconified(true));
        int at = bar.getChildren().indexOf(clock) + 1;
        bar.getChildren().add(at, minimize);
        if (bar instanceof HBox) HBox.setHgrow(minimize, javafx.scene.layout.Priority.NEVER);
    }
}
