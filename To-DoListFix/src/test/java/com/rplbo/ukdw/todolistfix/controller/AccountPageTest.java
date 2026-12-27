package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static com.rplbo.ukdw.todolistfix.controller.FormDialogs.*;
import static org.junit.jupiter.api.Assertions.*;

/** F-28: halaman Akun & privasi menjelaskan ke mana data pergi, serta mengekspor dan menghapusnya. */
class AccountPageTest {

    @TempDir
    Path tmp;
    private Screen page;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        System.setProperty("pinnacle.prefs.node", "pinnacle-uji-akun");
        String hash = BCrypt.hashpw("rahasia-rina", BCrypt.gensalt(4));
        sql("UPDATE users SET password = '" + hash + "' WHERE id = 1");
        sql("INSERT INTO users (id, username, password) VALUES (2, 'budi', '" + hash + "')");
        sql("INSERT INTO task (judul, idUser) VALUES ('Tugas rina', 1), ('Tugas budi', 2)");
        page = fx(() -> {
            Screen s = load("akun");
            Stage stage = new Stage();
            stage.setScene(s.root().getScene());
            stage.setOpacity(0);
            stage.show();
            return s;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        SessionHelper.setCurrentUser(-1);
        System.clearProperty("pinnacle.prefs.node");
        if (page != null) fx(() -> { List.copyOf(Window.getWindows()).forEach(Window::hide); return null; });
    }

    private void click(String button) { Platform.runLater(() -> page.<Button>node(button).fire()); }

    @Test
    void thePageSaysWhatIsStoredAndWhatIsSent() throws Exception {
        String text = fx(() -> DashboardTest.text(page.root()));
        for (String part : List.of("Tersimpan di komputer ini", tmp.toString(), "tidak dienkripsi", "Dikirim ke Claude (Anthropic)",
                "brief yang kamu tempel", "Tidak pernah dikirim: username, password, dan PIN", "secara permanen")) {
            assertTrue(text.contains(part), part + " tidak ada di: " + text);
        }
    }

    @Test
    void deletingNeedsThePasswordAndLogsOut() throws Exception {
        click("btnDelete");
        DialogPane dialog = dialog("Hapus akun rina?");
        Button delete = fx(() -> button(dialog, ButtonBar.ButtonData.OK_DONE));
        assertFalse(delete.isDefaultButton(), "Enter tidak boleh menghapus akun");
        assertTrue(delete.getStyleClass().contains("btn-danger"));
        assertTrue(fx(() -> DashboardTest.text(dialog)).contains("dihapus permanen dan tidak bisa dikembalikan"));

        assertEquals("Isi password akunmu.", submit(dialog));
        assertEquals("Password akun salah.", submit(dialog, "passwordField", "salah"));
        assertEquals(2, count("SELECT COUNT(*) FROM users"));
        assertEquals(1, SessionHelper.getUserId());

        fx(() -> { ((TextField) dialog.lookup("#passwordField")).setText("rahasia-rina"); return null; });
        Platform.runLater(delete::fire);
        waitFor("akun terhapus", () -> SessionHelper.getUserId() == -1);
        assertEquals(0, count("SELECT COUNT(*) FROM users WHERE username = 'rina'"));
        assertEquals(0, count("SELECT COUNT(*) FROM task WHERE idUser = 1"));
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE idUser = 2"), "tugas Budi tetap ada");
    }

    @Test
    void cancellingKeepsTheAccount() throws Exception {
        click("btnDelete");
        DialogPane dialog = dialog("Hapus akun rina?");
        fx(() -> { button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });
        waitFor("dialog tertutup", () -> find("Hapus akun rina?") == null);
        assertEquals(1, SessionHelper.getUserId());
        assertEquals(2, count("SELECT COUNT(*) FROM users"));
    }

    @Test
    void exportingNeedsThePassword() throws Exception {
        click("btnExport");
        DialogPane dialog = dialog("Ekspor data");
        assertEquals("Password akun salah.", submit(dialog, "passwordField", "salah"));
        fx(() -> { button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });

        Path file = tmp.resolve("data.json");
        Platform.runLater(() -> AccountController.export(file));
        waitFor("file ekspor", () -> Files.isRegularFile(file));
        String json = Files.readString(file);
        assertTrue(json.contains("Tugas rina") && !json.contains("budi"), json);
    }
}
