package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FakeProxy;
import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Pengguna baru bisa mengaktifkan AI dari dalam aplikasi. */
class AiSettingsDialogTest {

    @TempDir
    Path tmp;
    private boolean ready;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        Assumptions.assumeFalse(ClaudeClientFactory.isActive(), "ada kredensial AI di environment");
        // Kelas test lain di JVM yang sama mungkin meninggalkan agen tiruan.
        AgentSession.configure(null, null);
        ready = true;
    }

    @AfterEach
    void tearDown() throws Exception {
        SessionHelper.setCurrentUser(-1);
        System.clearProperty("anthropic.baseUrl");
        System.clearProperty("pinnacle.builtin");
        if (ready) fx(() -> { List.copyOf(Window.getWindows()).forEach(Window::hide); return null; });
    }

    private static Screen agent() throws Exception {
        return fx(() -> {
            Screen s = load("agent");
            s.<TextArea>node("txtBrief").setText("Mau bikin logo");
            return s;
        });
    }

    /** Dialog di dalam jendela supaya tombol Simpan bisa menutupnya. */
    private static Screen dialog() throws Exception {
        return fx(() -> {
            Screen s = load("pengaturanai", 520, 470);
            Stage stage = new Stage();
            stage.setOpacity(0);
            stage.setScene(s.root().getScene());
            stage.show();
            return s;
        });
    }

    private static String submit(Screen s, String button, String url, String code) throws Exception {
        fx(() -> {
            s.<TextField>node("txtBaseUrl").setText(url);
            s.<TextField>node("txtAccessCode").setText(code);
            s.<Button>node(button).fire();
            return null;
        });
        waitFor("jawaban", () -> !s.<Button>node("btnTest").isDisabled());
        return fx(() -> s.<Label>node("lblStatus").getText());
    }

    @Test
    void newUsersCanActivateAiWithoutEditingFiles() throws Exception {
        Screen before = agent();
        assertTrue(fx(() -> before.<HBox>node("aiNotice").isVisible()));
        assertTrue(fx(() -> before.<Button>node("btnRun").isDisabled()), "agen belum bisa dijalankan");

        try (FakeProxy proxy = FakeProxy.answering("ok")) {
            Screen dialog = dialog();
            assertInstanceOf(PasswordField.class, fx(() -> dialog.node("txtAccessCode")), "kode akses harus tersamar");
            assertEquals("Terhubung. AI siap dipakai setelah kamu simpan.", submit(dialog, "btnTest", proxy.url(), "kode-juri"));
            assertFalse(Files.exists(ClaudeClientFactory.configFile()), "tes tidak menyimpan apa pun");
            submit(dialog, "btnSave", proxy.url(), "kode-juri");
            assertFalse(fx(() -> dialog.root().getScene().getWindow().isShowing()), "dialog tertutup setelah disimpan");
        }

        Screen after = agent();
        assertFalse(fx(() -> after.<HBox>node("aiNotice").isVisible()));
        assertFalse(fx(() -> after.<Button>node("btnRun").isDisabled()));
        Screen reopened = dialog();
        assertEquals("kode-juri", fx(() -> reopened.<TextField>node("txtAccessCode").getText()));
        fx(() -> { reopened.root().getScene().getWindow().hide(); return null; });
    }

    private static String submitKey(Screen s, String button, String key) throws Exception {
        fx(() -> {
            s.<ToggleButton>node("btnApiKey").setSelected(true);
            s.<TextField>node("txtApiKey").setText(key);
            s.<Button>node(button).fire();
            return null;
        });
        waitFor("jawaban", () -> !s.<Button>node("btnTest").isDisabled());
        return fx(() -> s.<Label>node("lblStatus").getText());
    }

    /** N-26: API key sendiri bisa dipasang permanen dari dialog. */
    @Test
    void anOwnApiKeyCanBeSavedInTheDialog() throws Exception {
        Screen s = dialog();
        assertTrue(fx(() -> s.<ToggleButton>node("btnProxy").isSelected() && !s.<VBox>node("apiKeyFields").isVisible()), "awalnya proxy");
        assertInstanceOf(PasswordField.class, fx(() -> s.node("txtApiKey")), "API key harus tersamar");
        assertEquals("Isi API key dulu.", submitKey(s, "btnTest", " "));
        String message = submitKey(s, "btnSave", "key rahasia");
        assertTrue(message.contains("tanpa spasi") && !message.contains("key rahasia"), message);
        assertTrue(fx(() -> s.<VBox>node("apiKeyFields").isVisible() && !s.<VBox>node("proxyFields").isVisible()));
        try (FakeProxy anthropic = FakeProxy.failing(401, "authentication_error")) {
            System.setProperty("anthropic.baseUrl", anthropic.url());
            assertEquals("API key ditolak. Periksa lagi key-nya di Pengaturan AI.", submitKey(s, "btnTest", "key-salah"));
        }
        assertFalse(Files.exists(ClaudeClientFactory.configFile()));
        try (FakeProxy anthropic = FakeProxy.answering("ok")) {
            System.setProperty("anthropic.baseUrl", anthropic.url());
            assertEquals("Terhubung. AI siap dipakai setelah kamu simpan.", submitKey(s, "btnTest", "key-tiruan"));
            submitKey(s, "btnSave", "key-tiruan");
        }
        assertFalse(fx(() -> s.root().getScene().getWindow().isShowing()), "dialog tertutup setelah disimpan");
        Screen agent = agent();
        assertFalse(fx(() -> agent.<HBox>node("aiNotice").isVisible() || agent.<Button>node("btnRun").isDisabled()));

        Screen reopened = dialog();
        assertTrue(fx(() -> reopened.<ToggleButton>node("btnApiKey").isSelected()));
        assertEquals("key-tiruan", fx(() -> reopened.<TextField>node("txtApiKey").getText()));
        fx(() -> { reopened.<ToggleButton>node("btnProxy").setSelected(true); return null; });
        assertEquals("Isi alamat proxy dan kode akses dulu.", submit(reopened, "btnSave", "", ""));
        assertEquals("key-tiruan", ClaudeClientFactory.apiKey(), "kolom proxy yang kosong tidak menghapus API key");
        submitKey(reopened, "btnSave", "");
        assertNull(ClaudeClientFactory.apiKey(), "mengosongkan kolomnya sendiri menghapus key");
    }

    /** Juri memasang rilis, masuk, lalu langsung menjalankan agen. */
    @Test
    void theBuiltInConnectionWorksWithoutTheDialogAndItsCodeStaysHidden() throws Exception {
        try (FakeProxy jury = FakeProxy.answering("ok")) {
            Path file = Files.writeString(tmp.resolve("koneksi-bawaan.properties"), "api.base_url=" + jury.url() + "\naccess_code=kode-bawaan\n");
            System.setProperty("pinnacle.builtin", file.toString());
            Screen agent = agent();
            assertFalse(fx(() -> agent.<HBox>node("aiNotice").isVisible() || agent.<Button>node("btnRun").isDisabled()));
            assertTrue(fx(() -> load("pengaturan").<Label>node("lblAi").getText()).startsWith("AI aktif lewat koneksi bawaan aplikasi"));

            Screen s = dialog();
            assertTrue(fx(() -> s.<Label>node("lblSource").isVisible()));
            assertEquals("", fx(() -> s.<TextField>node("txtBaseUrl").getText() + s.<TextField>node("txtAccessCode").getText()));
            assertEquals("Terhubung. AI siap dipakai.", submit(s, "btnTest", "", ""));
            assertTrue(jury.requests.get(0).contains("Bearer kode-bawaan"));
            submit(s, "btnSave", "", "");
            assertFalse(Files.exists(ClaudeClientFactory.configFile())
                    && Files.readString(ClaudeClientFactory.configFile()).contains("kode-bawaan"), "kode bawaan tidak ikut tersimpan");
            assertTrue(ClaudeClientFactory.usesBuiltIn());
        }
    }

    @Test
    void mistakesAreExplainedAndNothingIsSaved() throws Exception {
        Screen s = dialog();
        assertEquals("Isi alamat proxy dan kode akses dulu.", submit(s, "btnTest", "", ""));
        assertEquals("Isi juga alamat proxy.", submit(s, "btnSave", "", "kode"));
        assertEquals("Isi juga kode aksesnya.", submit(s, "btnSave", "proxy.dev", " "));
        assertEquals("Alamat proxy harus diawali https://", submit(s, "btnSave", "http://proxy.dev", "kode"));
        String message = submit(s, "btnSave", "proxy.dev", "kode rahasia");
        assertTrue(message.contains("tanpa spasi") && !message.contains("kode rahasia"), message);
        try (FakeProxy proxy = FakeProxy.failing(401, "authentication_error")) {
            message = submit(s, "btnTest", proxy.url(), "kode-salah");
            assertEquals("Kode akses AI ditolak. Periksa lagi kodenya di Pengaturan AI.", message);
        }
        assertFalse(Files.exists(ClaudeClientFactory.configFile()));
        fx(() -> { s.root().getScene().getWindow().hide(); return null; });
    }

    @Test
    void unsafeSettingsFromTheFileAreExplained() throws Exception {
        for (String[] c : new String[][]{
                {"api.base_url=http://proxy.dev\naccess_code=kode\n", "Alamat proxy harus diawali https://. Perbaiki di Pengaturan AI."},
                {"api.base_url=https://proxy.dev\n", "Alamat proxy sudah diisi, tetapi kode aksesnya belum. Lengkapi di Pengaturan AI."}}) {
            Files.writeString(ClaudeClientFactory.configFile(), c[0]);
            Screen agent = agent();
            assertTrue(fx(() -> agent.<HBox>node("aiNotice").isVisible() && agent.<Button>node("btnRun").isDisabled()));
            assertEquals(c[1], fx(() -> agent.<Label>node("lblAiNotice").getText()));
            Screen dialog = dialog();
            assertEquals(c[1], fx(() -> dialog.<Label>node("lblStatus").getText()));
            fx(() -> { dialog.root().getScene().getWindow().hide(); return null; });
        }
    }

    @Test
    void replacedAgentsDoNotNeedCredentials() throws Exception {
        AgentSession.configure(() -> new AgentOrchestrator(p -> null, PinnacleTools.registry(), DatabaseUtil::getConnection, "m", tmp),
                () -> new PlanExecutor(DatabaseUtil::getConnection, tmp, PinnacleTools.registry()));
        assertTrue(AgentSession.isAiActive());
        AgentSession.configure(null, null);
        assertFalse(AgentSession.isAiActive());
    }
}
