package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.controller.ProjectController;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Berpindah halaman di jendela utama: judul jendela, fokus keyboard, dan menu samping mengikuti halamannya. */
class NavigationTest {

    /** Menu samping dan judul jendela yang diharapkan setelah diklik. */
    private static final Map<String, String> PAGES = new LinkedHashMap<>();
    static {
        PAGES.put("btnHome", "Pinnacle - Dashboard");
        PAGES.put("btnAgent", "Pinnacle - Agen AI");
        PAGES.put("btnLog", "Pinnacle - Log Aktivitas");
        PAGES.put("btnSemuaTugas", "Pinnacle - Semua Tugas");
        PAGES.put("btnKategori", "Pinnacle - Proyek");
        PAGES.put("btnPrioritas", "Pinnacle - Prioritas");
        PAGES.put("btnSettings", "Pinnacle - Pengaturan");
    }

    @TempDir
    Path tmp;
    private Stage window;

    @BeforeEach
    void setUp() throws Exception {
        System.setProperty("pinnacle.prefs.node", "pinnacle-test-" + UUID.randomUUID());
        requireToolkit();
        useTemporaryDatabase(tmp);
        sql("INSERT INTO kategori (id, nama_kategori, user_id) VALUES (1, 'Logo', 1)");
        window = fx(() -> {
            Stage stage = new Stage();
            stage.setOpacity(0);
            useMainWindow(stage);
            ToDoListApplication.installWindowSizing(stage);
            stage.setScene(new Scene(new StackPane()));
            stage.show();
            ToDoListApplication.setRoot("login", "Pinnacle - Masuk", false);
            return stage;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        if (window != null) { // tanpa layar, setUp dilewati tetapi tearDown tetap berjalan
            fx(() -> { window.hide(); useMainWindow(null); return null; });
            SessionHelper.clearUserId();
        }
        java.util.prefs.Preferences.userRoot().node(System.getProperty("pinnacle.prefs.node")).removeNode();
        System.clearProperty("pinnacle.prefs.node");
    }

    private Parent root() { return window.getScene().getRoot(); }

    private static void press(Node node) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
            Event.fireEvent(node, new KeyEvent(type, "", "", KeyCode.ENTER, false, false, false, false));
        }
    }

    private String title() throws Exception { return fx(window::getTitle); }

    private void open(String menu) throws Exception {
        fx(() -> { press(root().lookup("#" + menu)); return null; });
        Thread.sleep(60); // JavaFX memilih fokus awal di giliran gambar berikutnya
    }

    private String focused() throws Exception {
        return fx(() -> window.getScene().getFocusOwner() == null ? null : window.getScene().getFocusOwner().getId());
    }

    private List<String> menu() throws Exception {
        return fx(() -> root().lookupAll(".nav-label").stream().map(n -> ((Label) n).getText()).toList());
    }

    /** N-30 dan N-31, dari setiap halaman ke setiap halaman. */
    @Test
    void titleAndFocusFollowThePage() throws Exception {
        fx(() -> { ToDoListApplication.setRoot("todolist", "Pinnacle - Dashboard", false); return null; });
        for (String from : PAGES.keySet()) {
            for (String to : PAGES.keySet()) {
                open(from);
                open(to);
                assertEquals(PAGES.get(to), title(), from + " ke " + to);
                assertEquals(to, focused(), from + " ke " + to);
            }
        }
    }

    @Test
    void pagesWithoutTheirOwnMenuFollowToo() throws Exception {
        fx(() -> { ToDoListApplication.setRoot("todolist", "Pinnacle - Dashboard", false); return null; });
        open("btnSemuaTugas");
        fx(() -> { ((Button) root().lookup("#btnTambahTugas")).fire(); return null; });
        Thread.sleep(60);
        assertEquals("Pinnacle - Tambah Tugas", title());
        assertEquals("btnSemuaTugas", focused());
        for (String to : PAGES.keySet()) {
            fx(() -> { ToDoListApplication.setRoot("tambahtugas", "Pinnacle - Tambah Tugas", false); return null; });
            open(to);
            assertEquals(PAGES.get(to), title(), "dari Tambah Tugas ke " + to);
        }
        fx(() -> { ProjectController.open(1); return null; });
        Thread.sleep(60);
        assertEquals("Pinnacle - Proyek", title());
        assertEquals("btnKategori", focused());
        open("btnHome");
        fx(() -> {
            TextField search = (TextField) root().lookup("#searchbox");
            search.setText("logo");
            search.fireEvent(new javafx.event.ActionEvent());
            return null;
        });
        assertEquals("Pinnacle - Hasil Pencarian", title());
    }

    @Test
    void signingInAndOutChangesTheTitle() throws Exception {
        sql("UPDATE users SET password = '" + org.mindrot.jbcrypt.BCrypt.hashpw("rahasia-rina", org.mindrot.jbcrypt.BCrypt.gensalt(4)) + "' WHERE id = 1");
        fx(() -> { ((javafx.scene.control.Hyperlink) root().lookup("#registerLink")).fire(); return null; });
        assertEquals("Pinnacle - Daftar", title());
        fx(() -> { ((javafx.scene.control.Hyperlink) root().lookup("#loginLink")).fire(); return null; });
        assertEquals("Pinnacle - Masuk", title());
        for (String page : PAGES.keySet()) {
            fx(() -> {
                ((TextField) root().lookup("#usernameField")).setText("rina");
                ((TextField) root().lookup("#passwordField")).setText("rahasia-rina");
                ((Button) root().lookup("#loginButton")).fire();
                return null;
            });
            waitFor("dashboard", () -> root().lookup("#btnHome") != null);
            assertEquals("Pinnacle - Dashboard", title());
            open(page);
            open("btnLogOut");
            assertEquals("Pinnacle - Masuk", title(), "keluar akun dari " + page);
            assertEquals(-1, SessionHelper.getUserId());
        }
    }

    /** N-34: menunya sama di setiap halaman, termasuk "Tutup aplikasi". */
    @Test
    void everyPageHasTheSameMenu() throws Exception {
        fx(() -> { ToDoListApplication.setRoot("todolist", "Pinnacle - Dashboard", false); return null; });
        List<String> dashboard = menu();
        assertEquals("Tutup aplikasi", dashboard.get(dashboard.size() - 1), dashboard.toString());
        for (String page : List.of("agent", "reviewplan", "activitylog", "semuatugas", "tambahtugas", "kategori", "proyek", "prioritas", "pengaturan")) {
            fx(() -> { ToDoListApplication.setRoot(page, page, false); return null; });
            assertEquals(dashboard, menu(), page);
        }
    }
}
