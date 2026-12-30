package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.controller.ProjectController;
import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.CheckBox;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.fx;
import static com.rplbo.ukdw.todolistfix.FxTestSupport.sql;
import static org.junit.jupiter.api.Assertions.*;

/** N-17 dan N-18: semua yang bisa diklik juga bisa dijalankan dari keyboard, dan setiap kolom isian punya nama. */
class KeyboardAccessTest {

    private static final List<String> SCREENS = List.of("todolist", "agent", "reviewplan", "semuatugas", "prioritas",
            "kategori", "kategori#btnDaftar", "proyek", "activitylog", "pengaturan", "tambahtugas", "edittugas", "formkategori", "pengaturanai", "pengaturangmail", "login", "register");

    @TempDir Path dir;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.requireToolkit();
        FxTestSupport.useTemporaryDatabase(dir);
        sql("INSERT INTO kategori (id, nama_kategori, user_id) VALUES (1, 'Logo', 1)");
        sql("INSERT INTO task (judul, deskripsi, prioritas, deadline, idUser, kategori_id) VALUES ('Sketsa', '', 1, '2027-01-04T17:00', 1, 1)");
        // Supaya kalender Dashboard juga punya tanggal bertugas.
        sql("INSERT INTO task (judul, deskripsi, prioritas, deadline, idUser, kategori_id) VALUES ('Revisi', '', 0, '" + LocalDate.now() + "T17:00', 1, 1)");
        fx(() -> { ProjectController.open(1); return null; });
    }

    @Test
    void everyClickableNodeWorksFromTheKeyboardAndHasAName() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String name : SCREENS) {
            for (Node node : fx(() -> nodesOf(FxTestSupport.load(name)))) {
                String where = name + ": " + node.getClass().getSimpleName() + " " + node.getId();
                if (node instanceof ButtonBase b) {
                    boolean acts = b.getOnAction() != null || b instanceof ToggleButton || b instanceof CheckBox;
                    if (!acts || b.getOnMouseClicked() != null) problems.add(where + " hanya bisa diklik mouse");
                    if (blank(b.getText()) && blank(b.getAccessibleText())) problems.add(where + " tanpa nama");
                } else if (node.getOnMouseClicked() != null) {
                    if (node instanceof Control || !node.isFocusTraversable()) problems.add(where + " hanya bisa diklik mouse");
                    String label = node.getAccessibleText();
                    if (blank(label) || label.matches(".*[a-z][A-Z].*")) problems.add(where + " bernama \"" + label + "\"");
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void everyInputFieldHasAName() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String name : SCREENS) {
            List<Node> nodes = fx(() -> nodesOf(FxTestSupport.load(name)));
            Set<Node> labelled = new HashSet<>();
            for (Node node : nodes) if (node instanceof Label l && l.getLabelFor() != null) labelled.add(l.getLabelFor());
            for (Node node : nodes) {
                boolean input = node instanceof TextInputControl || node instanceof ComboBoxBase<?>;
                if (input && !labelled.contains(node) && blank(node.getAccessibleText())) {
                    problems.add(name + ": " + node.getClass().getSimpleName() + " " + node.getId());
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void enterAndSpaceRunAButtonOnce() throws Exception {
        for (KeyCode key : List.of(KeyCode.ENTER, KeyCode.SPACE)) {
            assertEquals(1, fx(() -> {
                Screen login = FxTestSupport.load("login");
                AtomicInteger runs = new AtomicInteger();
                ButtonBase button = login.node("loginButton");
                assertNull(button.getOnKeyPressed(), "handler tombol tambahan membuat aksi jalan dua kali");
                button.setOnAction(e -> runs.incrementAndGet());
                press(button, key);
                return runs.get();
            }), "Tombol Masuk dengan " + key);
        }
    }

    /** Narrator menjalankan elemen dengan perintah "Invoke" (FIRE), bukan dengan menekan Enter. */
    @Test
    void screenReaderInvokeOpensThePage() throws Exception {
        Stage window = fx(() -> {
            Stage stage = new Stage();
            ToDoListApplication.installWindowSizing(stage); // memasang menu "Pengaturan" di setiap halaman
            stage.setScene(new Scene(new StackPane()));
            FxTestSupport.useMainWindow(stage);
            ToDoListApplication.setRoot("todolist", "Pinnacle - Dashboard", false);
            return stage;
        });
        try {
            for (var page : Map.of("btnSemuaTugas", "Pinnacle - Semua Tugas", "btnKategori", "Pinnacle - Proyek",
                    "btnSettings", "Pinnacle - Pengaturan").entrySet()) {
                fx(() -> {
                    ToDoListApplication.setRoot("todolist", "Pinnacle - Dashboard", false);
                    window.getScene().getRoot().lookup("#" + page.getKey()).executeAccessibleAction(AccessibleAction.FIRE);
                    // Aksi yang membuka dialog tidak boleh menahan pembaca layar, jadi baru jalan setelah perintahnya selesai.
                    assertEquals("Pinnacle - Dashboard", window.getTitle());
                    return null;
                });
                assertEquals(page.getValue(), fx(window::getTitle));
            }
        } finally {
            fx(() -> { FxTestSupport.useMainWindow(null); return null; });
        }
    }

    /** Selama perintah "Invoke" belum selesai, pembaca layar tidak bisa membaca apa pun, termasuk dialog yang baru dibuka. */
    @Test
    void screenReaderInvokeDoesNotWaitForTheDialog() throws Exception {
        ShellChrome.deferScreenReaderActions();
        Stage window = fx(() -> show(FxTestSupport.load("kategori")));
        AtomicInteger finished = new AtomicInteger();
        try {
            for (int i = 0; i < 2; i++) { // perintah kedua tiba saat dialognya sudah terbuka
                Platform.runLater(() -> {
                    window.getScene().lookup(".btn-success").executeAccessibleAction(AccessibleAction.FIRE);
                    finished.incrementAndGet();
                });
            }
            FxTestSupport.waitFor("dialog tambah proyek", () -> dialogs(window).size() > 0);
            assertEquals(2, fx(finished::get), "Invoke tertahan sampai dialognya ditutup");
            assertEquals(1, fx(() -> dialogs(window).size()), "jendela di belakang dialog modal ikut bereaksi");
        } finally {
            fx(() -> { dialogs(window).forEach(Window::hide); window.hide(); return null; });
        }
    }

    /** Aksi tombol dihentikan sebelum jalan; yang diperiksa hanya kapan dan berapa kali ia dipanggil. */
    @Test
    void screenReaderRunsEveryButtonOnceAfterTheCommand() throws Exception {
        ShellChrome.deferScreenReaderActions();
        ShellChrome.deferScreenReaderActions(); // dipasang dua kali pun aksinya tetap sekali
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (String name : SCREENS) {
            Screen screen = fx(() -> FxTestSupport.load(name));
            Stage window = fx(() -> show(screen));
            List<Node> nodes = new ArrayList<>(fx(() -> nodesOf(screen)));
            nodes.sort(Comparator.comparing(n -> n instanceof ToggleButton)); // pilihan menggambar ulang isi layar, jadi terakhir
            for (Node node : nodes) {
                if (!(node instanceof ButtonBase button) || fx(button::isDisabled)) continue;
                checked++;
                AtomicInteger runs = new AtomicInteger();
                int during = fx(() -> {
                    button.addEventFilter(ActionEvent.ACTION, e -> { runs.incrementAndGet(); e.consume(); });
                    button.executeAccessibleAction(AccessibleAction.FIRE);
                    return runs.get();
                });
                int after = fx(runs::get);
                if (during != 0 || after != 1) {
                    problems.add(name + ": " + button.getId() + " \"" + button.getText() + "\" jalan " + during + " kali di dalam perintah, " + after + " kali seluruhnya");
                }
            }
            fx(() -> { window.hide(); return null; });
        }
        assertEquals(List.of(), problems);
        assertTrue(checked > 50, "hanya " + checked + " tombol diperiksa");
    }

    private static Stage show(Screen screen) {
        Stage stage = new Stage();
        stage.setOpacity(0);
        stage.setScene(screen.root().getScene());
        stage.show();
        return stage;
    }

    private static List<Window> dialogs(Stage owner) {
        return Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() == owner).toList();
    }

    /** Klik dicatat lalu dihentikan sebelum sampai ke aksinya, supaya "Tutup aplikasi" pun bisa ikut diperiksa. */
    @Test
    void everyClickableNodeRunsOncePerCommand() throws Exception {
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (String name : SCREENS) {
            for (Node node : fx(() -> nodesOf(FxTestSupport.load(name)))) {
                boolean emptyDay = node.getStyleClass().contains("cal-day") && !node.getStyleClass().contains("has-task");
                if (node instanceof Control || node.getOnMouseClicked() == null && !emptyDay) continue;
                checked++;
                String where = name + ": " + node.getClass().getSimpleName() + " " + node.getId() + " \"" + node.getAccessibleText() + "\"";
                if (node.getAccessibleRole() != AccessibleRole.BUTTON || blank(node.getAccessibleText())) problems.add(where + " bukan tombol bernama");
                AtomicInteger clicks = new AtomicInteger();
                fx(() -> {
                    node.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> { clicks.incrementAndGet(); e.consume(); });
                    node.executeAccessibleAction(AccessibleAction.FIRE);
                    return null;
                });
                fx(() -> null); // FIRE dijalankan di giliran berikutnya
                if (clicks.getAndSet(0) != 1) problems.add(where + " tidak merespons FIRE");
                if (emptyDay) continue; // sengaja tidak ikut urutan Tab
                for (KeyCode key : List.of(KeyCode.ENTER, KeyCode.SPACE)) {
                    fx(() -> { press(node, key); return null; });
                    if (clicks.getAndSet(0) != 1) problems.add(where + " tidak jalan tepat sekali dengan " + key);
                }
            }
        }
        assertEquals(List.of(), problems);
        assertTrue(checked > 100, "hanya " + checked + " elemen diperiksa");
    }

    @Test
    void linksOnTheAuthScreensAreRealLinks() throws Exception {
        assertInstanceOf(Hyperlink.class, fx(() -> FxTestSupport.load("login").<Node>node("registerLink")));
        assertInstanceOf(Hyperlink.class, fx(() -> FxTestSupport.load("register").<Node>node("loginLink")));
    }

    private static void press(Node node, KeyCode key) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
            Event.fireEvent(node, new KeyEvent(type, "", "", key, false, false, false, false));
        }
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    /** Semua node milik aplikasi; bagian dalam kontrol (misalnya editor DatePicker) dilewati. */
    private static List<Node> nodesOf(Screen screen) {
        List<Node> nodes = new ArrayList<>();
        collect(screen.root(), nodes);
        return nodes;
    }

    private static void collect(Node node, List<Node> nodes) {
        nodes.add(node);
        if (node instanceof ScrollPane sp) {
            if (sp.getContent() != null) collect(sp.getContent(), nodes);
        } else if (node instanceof Parent p && !(node instanceof TextInputControl) && !(node instanceof ComboBoxBase<?>)
                && !(node instanceof Labeled)) {
            for (Node child : p.getChildrenUnmodifiable()) collect(child, nodes);
        }
    }
}
