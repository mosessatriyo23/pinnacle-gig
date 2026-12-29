package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.UserProfile;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mindrot.jbcrypt.BCrypt;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static com.rplbo.ukdw.todolistfix.controller.FormDialogs.*;
import static org.junit.jupiter.api.Assertions.*;

/** Halaman Pengaturan: profil dan foto, koneksi AI, serta (F-28) penjelasan, ekspor, dan penghapusan data. */
class SettingsPageTest {

    @TempDir
    Path tmp;
    private Screen page;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        System.setProperty("pinnacle.prefs.node", "pinnacle-uji-pengaturan");
        String hash = BCrypt.hashpw("rahasia-rina", BCrypt.gensalt(4));
        sql("UPDATE users SET password = '" + hash + "' WHERE id = 1");
        sql("INSERT INTO users (id, username, password) VALUES (2, 'budi', '" + hash + "')");
        sql("INSERT INTO task (judul, idUser) VALUES ('Tugas rina', 1), ('Tugas budi', 2)");
        page = fx(() -> {
            Screen s = load("pengaturan");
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
        String data = tab("tabData", "paneData"), ai = tab("tabAi", "paneAi");
        for (String part : List.of("Tersimpan di komputer ini", tmp.toString(), "profil dan foto", "izin Gmail, tidak dienkripsi", "secara permanen")) {
            assertTrue(data.contains(part), part + " tidak ada di: " + data);
        }
        for (String part : List.of("Yang dikirim ke Claude (Anthropic)", "brief yang kamu tempel",
                "Tidak pernah dikirim: username, password, dan PIN, begitu juga profil dan fotomu", "Alamat dan nomor penerima")) {
            assertTrue(ai.contains(part), part + " tidak ada di: " + ai);
        }
        String mail = tab("tabMail", "paneMail");
        for (String part : List.of("Email baru terkirim setelah kamu menekan Jalankan dan memasukkan PIN", "tidak bisa membaca inbox-mu")) {
            assertTrue(mail.contains(part), part + " tidak ada di: " + mail);
        }
    }

    /** Membuka satu tab, memastikan hanya isinya yang tampil, lalu mengembalikan teksnya. */
    private String tab(String button, String pane) throws Exception {
        return fx(() -> {
            page.<ToggleButton>node(button).fire();
            for (String each : List.of("paneProfile", "paneAi", "paneMail", "paneData")) {
                assertEquals(each.equals(pane), page.<Node>node(each).isVisible(), each);
                assertEquals(each.equals(pane), page.<Node>node(each).isManaged(), each);
            }
            page.<ToggleButton>node(button).fire(); // klik kedua tidak mengosongkan halaman
            assertTrue(page.<Node>node(pane).isVisible());
            return DashboardTest.text(page.node(pane));
        });
    }

    @Test
    void theSettingsMenuIsOnEveryPage() throws Exception {
        for (String name : List.of("todolist", "agent", "reviewplan", "semuatugas", "prioritas", "kategori", "activitylog", "tambahtugas", "pengaturan")) {
            fx(() -> {
                Parent root = load(name).root();
                assertEquals(1, root.lookupAll("#btnSettings").size(), name);
                Node item = root.lookup("#btnSettings");
                assertEquals("Pengaturan", item.getAccessibleText());
                assertTrue(item.isFocusTraversable(), name);
                assertEquals(name.equals("pengaturan"), item.getStyleClass().contains("active"), name);
                assertEquals("rina", ((Label) root.lookup(".user-name")).getText(), name);
                return null;
            });
        }
    }

    @Test
    void theProfileIsShownInTheSidebarButNotUsedToSignIn() throws Exception {
        assertEquals("Lihat profil", sidebar(".user-role"));
        click("btnProfile");
        DialogPane dialog = dialog("Ubah profil");
        assertEquals("Nama tampilan paling panjang 40 karakter.", submit(dialog, "displayNameField", "a".repeat(41)));
        assertEquals("Pekerjaan paling panjang 40 karakter.", submit(dialog, "displayNameField", "  Rina Lestari ", "jobField", "b".repeat(41)));
        fx(() -> { ((TextField) dialog.lookup("#jobField")).setText("Desainer grafis"); return null; });
        Platform.runLater(() -> button(dialog, ButtonBar.ButtonData.OK_DONE).fire());
        waitFor("nama baru", () -> "Rina Lestari".equals(page.<Label>node("lblDisplayName").getText()));
        assertEquals("Rina Lestari", sidebar(".user-name"));
        assertEquals("Desainer grafis", sidebar(".user-role"));
        assertEquals("Rina Lestari", fx(() -> ((Label) load("todolist").root().lookup(".user-name")).getText()), "halaman lain ikut berubah");
        assertEquals(1, count("SELECT COUNT(*) FROM users WHERE id = 1 AND username = 'rina'"));

        click("btnDelete");
        assertNotNull(dialog("Hapus akun rina?"), "yang dihapus disebut dengan username-nya");
    }

    @Test
    void anEmptyNameFallsBackToTheUsername() throws Exception {
        UserProfile.saveText(1, "Rina Lestari", "Desainer");
        click("btnProfile");
        DialogPane dialog = dialog("Ubah profil");
        fx(() -> {
            ((TextField) dialog.lookup("#displayNameField")).setText(" ");
            ((TextField) dialog.lookup("#jobField")).setText("");
            return null;
        });
        Platform.runLater(() -> button(dialog, ButtonBar.ButtonData.OK_DONE).fire());
        waitFor("dialog tertutup", () -> find("Ubah profil") == null);
        assertEquals("rina", sidebar(".user-name"));
        assertEquals("Lihat profil", sidebar(".user-role"));
    }

    @Test
    void aPhotoReplacesTheIconUntilItIsRemoved() throws Exception {
        Path file = tmp.resolve("foto.png");
        ImageIO.write(new BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        assertEquals(0, photos());
        assertFalse(fx(() -> page.<Node>node("btnRemovePhoto").isVisible()));

        fx(() -> { page.<SettingsController>controller().usePhoto(file); return null; });
        assertEquals(2, photos(), "di halaman ini dan di sidebar");
        assertEquals("Ganti foto", fx(() -> page.<Button>node("btnPhoto").getText()));
        UserProfile.saveText(1, "Rina", null);
        assertNotNull(UserProfile.find(1).photo(), "mengubah nama tidak menghapus foto");

        Path broken = Files.writeString(tmp.resolve("rusak.jpg"), "bukan foto");
        Platform.runLater(() -> page.<SettingsController>controller().usePhoto(broken));
        waitFor("pesan kesalahan", () -> Window.getWindows().stream().anyMatch(w -> DashboardTest.text(w.getScene().getRoot()).contains("Foto tidak bisa dipakai")));
        assertNotNull(UserProfile.find(1).photo(), "foto lama tetap ada");

        fx(() -> { page.<Button>node("btnRemovePhoto").fire(); return null; });
        assertEquals(0, photos());
        assertNull(UserProfile.find(1).photo());
        assertEquals("Rina", UserProfile.find(1).displayName());
    }

    private int photos() throws Exception {
        return fx(() -> (int) page.root().lookupAll(".avatar").stream()
                .filter(a -> ((StackPane) a).getChildren().stream().anyMatch(Circle.class::isInstance)).count());
    }

    private String sidebar(String style) throws Exception { return fx(() -> ((Label) page.root().lookup(style)).getText()); }

    @Test
    void theAiTabSaysHowTheAppIsConnected() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.keySetByEnvironment() || ClaudeClientFactory.proxySetByEnvironment(), "AI diatur lewat environment");
        assertEquals("Hubungkan AI", fx(() -> load("pengaturan").<Button>node("btnAi").getText()));
        ClaudeClientFactory.saveApiKey("sk-ant-uji-pengaturan");
        String text = fx(() -> load("pengaturan").<Label>node("lblAi").getText());
        assertTrue(text.startsWith("AI aktif dengan API key yang tersimpan di komputer ini.") && !text.contains("sk-ant"), text);
        ClaudeClientFactory.saveProxy("http://localhost:1", "kode-uji");
        assertTrue(fx(() -> load("pengaturan").<Label>node("lblAi").getText()).startsWith("AI aktif lewat proxy."));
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
        Platform.runLater(() -> SettingsController.export(file));
        waitFor("file ekspor", () -> Files.isRegularFile(file));
        String json = Files.readString(file);
        assertTrue(json.contains("Tugas rina") && !json.contains("budi"), json);
    }
}
