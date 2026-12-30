package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.controller.SettingsController;
import com.rplbo.ukdw.todolistfix.controller.UserCard;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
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
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.Map;

/**
 * Perlengkapan bersama untuk setiap layar, dipasang saat root layar diganti:
 * <ul>
 *   <li>elemen yang hanya punya handler klik mouse (item sidebar, tombol ikon) bisa dijangkau
 *       dengan Tab dan dijalankan dengan Enter/Spasi, lengkap dengan nama untuk pembaca layar.
 *       Elemennya harus {@link ClickableHBox}, {@link ClickableStackPane}, atau {@link ClickableVBox},
 *       supaya pembaca layar juga bisa menjalankannya;</li>
 *   <li>aksi yang dijalankan pembaca layar tidak menahan pembaca layarnya saat membuka dialog;</li>
 *   <li>kartu pengguna di sidebar terisi dan membuka profilnya, dan menu "Pengaturan" ada di setiap halaman;</li>
 *   <li>fokus awal ada di menu halaman yang terbuka, bukan di menu pertama;</li>
 *   <li>tombol minimize di topbar layar aplikasi (jendelanya tanpa bingkai Windows).</li>
 * </ul>
 */
public final class ShellChrome {

    private static final String DONE = "pinnacle.chrome";
    private static final String MINIMIZE_ICON = "M5 12h14";
    private static final String SETTINGS_ICON = "M4 7h9M17 7h3M4 17h3M11 17h9M15 5a2 2 0 1 0 0 4a2 2 0 1 0 0-4zM9 15a2 2 0 1 0 0 4a2 2 0 1 0 0-4z";

    private ShellChrome() {}

    static void decorate(Parent root, Stage stage) {
        if (root == null || root.getProperties().containsKey(DONE)) return;
        root.getProperties().put(DONE, Boolean.TRUE);
        Node card = root.lookup(".user-card");
        if (card != null) {
            UserCard.show(root);
            makeClickable(card, "Lihat profil", SettingsController::open);
            addSettingsItem((Pane) card.getParent(), card, root.getStyleClass().contains("settings-page"));
        }
        root.lookupAll(".nav-item").forEach(ShellChrome::describe);
        makeKeyboardReachable(root);
        if (root.getStyleClass().contains("app-shell")) addMinimizeButton(root, stage);
        // Tanpa ini JavaFX memilih elemen pertama, jadi bingkai fokusnya selalu ada di "Dashboard".
        Node page = root.lookup(".nav-item.active");
        if (page != null) page.requestFocus();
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
                    click(node);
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

    /**
     * JavaFX menjalankan aksi tombol di dalam perintah "Invoke" dari pembaca layar. Bila aksinya membuka dialog, perintah
     * itu baru selesai setelah dialognya ditutup, dan selama itu pembaca layar tidak bisa membaca apa pun. Hampir semua
     * tombol bisa berujung ke dialog (minimal dialog kesalahan), jadi penundaannya dipasang di setiap jendela.
     */
    static void deferScreenReaderActions() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) change.getAddedSubList().forEach(w -> w.addEventFilter(ActionEvent.ACTION, DEFER));
        });
    }

    /** Satu objek untuk semua jendela, karena JavaFX tidak memasang filter yang sama dua kali. */
    private static final EventHandler<ActionEvent> DEFER = e -> {
        if (e instanceof DeferredAction || !(e.getTarget() instanceof Node node) || !fromScreenReader()) return;
        e.consume();
        afterCommand(node, () -> Event.fireEvent(node, new DeferredAction()));
    };

    /** Aksi yang sudah ditunda, supaya tidak ditunda lagi. */
    private static final class DeferredAction extends ActionEvent {}

    /** JavaFX tidak memberi tahu asal sebuah aksi, jadi dilihat dari pemanggilnya. */
    private static boolean fromScreenReader() {
        return StackWalker.getInstance().walk(calls -> calls.anyMatch(c -> c.getMethodName().equals("executeAccessibleAction")));
    }

    /** Perintah "Invoke" untuk {@link ClickableHBox} dan sejenisnya. */
    static void invoke(Node node) {
        afterCommand(node, () -> click(node));
    }

    /** Seperti mouse, tidak berlaku untuk elemen yang sudah hilang, dinonaktifkan, atau tertutup dialog modal. */
    private static void afterCommand(Node node, Runnable action) {
        Platform.runLater(() -> {
            if (node.getScene() != null && !node.isDisabled() && !behindDialog(node.getScene().getWindow())) action.run();
        });
    }

    private static boolean behindDialog(Window window) {
        return window != null && Window.getWindows().stream().anyMatch(w ->
                w instanceof Stage dialog && dialog.getOwner() == window && dialog.getModality() != Modality.NONE);
    }

    private static void click(Node node) {
        Event.fireEvent(node, new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null));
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

    /** Keterangan singkat di bawah nama menu. */
    private static final Map<String, String> MENU_HINTS = Map.of(
            "btnHome", "Ringkasan hari ini",
            "btnAgent", "Susun rencana dari chat",
            "btnLog", "Riwayat kerja agen",
            "btnSemuaTugas", "Daftar kerja dan arsip",
            "btnKategori", "Klien, fee, dan status",
            "btnPrioritas", "Yang harus didahulukan",
            "btnSettings", "Akun, AI, dan email");

    private static void describe(Node item) {
        String hint = item.getId() == null ? null : MENU_HINTS.get(item.getId());
        Node label = item.lookup(".nav-label");
        if (hint == null || label == null || !(item instanceof Pane row)) return;
        Label text = new Label(hint);
        text.getStyleClass().add("nav-hint");
        int at = row.getChildren().indexOf(label);
        row.getChildren().remove(label);
        row.getChildren().add(at, new VBox(label, text));
    }

    /** Menu terakhir, tepat di atas ruang kosong yang memisahkan menu dari kartu pengguna. */
    private static void addSettingsItem(Pane sidebar, Node card, boolean active) {
        Icon icon = new Icon(SETTINGS_ICON, 18, "nav-icon");
        Label label = new Label("Pengaturan");
        label.getStyleClass().add("nav-label");
        HBox item = new ClickableHBox();
        item.getChildren().addAll(icon, label);
        item.setId("btnSettings");
        item.getStyleClass().add("nav-item");
        if (active) item.getStyleClass().add("active");
        makeClickable(item, "Pengaturan", SettingsController::open);
        sidebar.getChildren().add(sidebar.getChildren().indexOf(card) - 1, item);
    }

    private static void addMinimizeButton(Parent root, Stage stage) {
        Node clock = root.lookup(".clock-pill");
        if (clock == null || !(clock.getParent() instanceof Pane bar)) return;
        Button minimize = new Button();
        minimize.setGraphic(new Icon(MINIMIZE_ICON, 16, "window-btn-icon"));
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
