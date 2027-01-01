package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FakeGoogle;
import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.Browser;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.PinService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static com.rplbo.ukdw.todolistfix.controller.FormDialogs.*;
import static org.junit.jupiter.api.Assertions.*;

/** Seperti pengguna: menghubungkan Gmail, mengedit pesan, memasukkan PIN, mengirim, dan membuka WhatsApp. */
class EmailScreensTest {

    @TempDir
    Path tmp;
    private final List<String> opened = new CopyOnWriteArrayList<>();
    private FakeGoogle google;
    private Screen page;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        System.setProperty("pinnacle.prefs.node", "pinnacle-uji-email");
        google = new FakeGoogle();
        Browser.openWithForTests(opened::add);
        AgentSession.configure(null, () -> new PlanExecutor(DatabaseUtil::getConnection, tmp.resolve("out"), PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4)));
        PinService.setPin(1, "123456");
    }

    @AfterEach
    void tearDown() throws Exception {
        Browser.openWithForTests(null);
        System.clearProperty("pinnacle.prefs.node");
        SessionHelper.setCurrentUser(-1);
        if (google == null) return; // tanpa layar, setUp dilewati tetapi tearDown tetap berjalan
        google.close();
        fx(() -> {
            List.copyOf(Window.getWindows()).forEach(Window::hide);
            AgentSession.configure(null, null);
            AgentSession.clear();
            return null;
        });
    }

    private void show(String screen) throws Exception {
        page = fx(() -> {
            Screen s = load(screen);
            Stage stage = new Stage();
            stage.setScene(s.root().getScene());
            stage.setOpacity(0);
            stage.show();
            return s;
        });
    }

    private static void connect() throws Exception { new GmailAccount("rina@gmail.com", "klien-uji", "kunci-uji", "izin-uji").save(1); }

    private PendingAction review(String body) throws Exception {
        PendingAction email = new PendingAction(1, PinnacleTools.registry().get("draft_client_email").orElseThrow(),
                Map.of("to_name", "Mbak Rina", "subject", "Penawaran", "body", body), "Draf email");
        fx(() -> AgentSession.finishRun(AgentSession.startRun(), new AgentRunResult("r1", AgentRunResult.Status.COMPLETED, "ok", List.of(email), 1, 2, 10, null)));
        show("reviewplan");
        return email;
    }

    private Button find(String text) {
        return all(page.node("actionList"), Button.class).stream().filter(b -> text.equals(b.getText())).findFirst().orElse(null);
    }

    private void press(String text) throws Exception {
        waitFor(text, () -> find(text) != null && !find(text).isDisabled());
        Platform.runLater(() -> find(text).fire());
    }

    private String texts() throws Exception {
        return fx(() -> String.join("\n", all(page.root(), Label.class).stream().map(Label::getText).toList()));
    }

    private void enterPin(String expectedRecipient) throws Exception {
        DialogPane pin = dialog("Masukkan PIN");
        String header = fx(() -> String.join(" ", all(pin.getHeader(), Label.class).stream().map(Label::getText).toList()));
        assertEquals(expectedRecipient != null, header.contains("langsung terkirim ke"), header);
        if (expectedRecipient != null) assertTrue(header.contains(expectedRecipient), header);
        submit(pin, "pinField", "123456");
    }

    @Test
    void theMessageCanBeEditedBeforeItIsSent() throws Exception {
        connect();
        sql("INSERT INTO kategori (id, nama_kategori, user_id, client_name) VALUES (1, 'Branding', 1, 'Mbak Rina')");
        PendingAction email = review("Teks asli dari agen");
        assertFalse(texts().contains("Kontaknya ikut disimpan"), "belum ada kontak yang diisi");
        assertTrue(texts().contains("Disimpan sebagai draf. Isi email penerima lewat Edit pesan"), texts());

        press("Edit pesan");
        DialogPane edit = dialog("Edit usulan #1");
        fx(() -> {
            List<TextField> fields = all(edit.getContent(), TextField.class);
            assertEquals(List.of("", "", "Mbak Rina", "Penawaran"), fields.stream().map(TextField::getText).toList());
            fields.get(0).setText("klien@contoh.com");
            fields.get(1).setText("0812-3456-7890");
            TextArea body = all(edit.getContent(), TextArea.class).get(0);
            assertEquals("Teks asli dari agen", body.getText());
            body.setText("Teks hasil edit & siap kirim");
            button(edit, ButtonBar.ButtonData.OK_DONE).fire();
            return null;
        });
        waitFor("hasil edit tampil", () -> "Teks hasil edit & siap kirim".equals(email.input().get("body")));
        String shown = texts();
        for (String part : List.of("Kepada: Mbak Rina (klien@contoh.com)", "Teks hasil edit & siap kirim", "langsung terkirim dari rina@gmail.com dan tidak bisa ditarik",
                "Kontaknya ikut disimpan di proyek \"Branding\".")) {
            assertTrue(shown.contains(part), part + " tidak tampil: " + shown);
        }
        assertEquals(0, google.emails().size(), "mengedit tidak mengirim");

        Platform.runLater(() -> page.<Button>node("btnExecute").fire());
        enterPin("klien@contoh.com");
        waitFor("terkirim", () -> email.status() == PendingAction.Status.EXECUTED && find("Buka di WhatsApp") != null);
        assertEquals(List.of("Teks hasil edit & siap kirim"), google.emails().stream().map(FakeGoogle::body).toList());
        assertEquals(1, count("SELECT COUNT(*) FROM kategori WHERE client_email = 'klien@contoh.com' AND client_whatsapp = '0812-3456-7890'"));

        press("Buka di WhatsApp");
        waitFor("tautan", () -> !opened.isEmpty());
        assertEquals(List.of("https://wa.me/6281234567890?text=Teks%20hasil%20edit%20%26%20siap%20kirim"), opened);
    }

    @Test
    void cancellingThePinSendsNothing() throws Exception {
        connect();
        PendingAction email = review("Halo");
        fx(() -> { email.input().put("to_email", "klien@contoh.com"); return null; });
        Platform.runLater(() -> page.<Button>node("btnExecute").fire());
        DialogPane pin = dialog("Masukkan PIN");
        fx(() -> { button(pin, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });
        waitFor("dialog tertutup", () -> FormDialogs.find("Masukkan PIN") == null);
        assertEquals(PendingAction.Status.APPROVED, email.status());
        assertEquals(0, google.emails().size());
    }

    @Test
    void aFailedEmailCanBeSentAgain() throws Exception {
        connect();
        google.on("/token", 0, "");
        PendingAction email = review("Halo");
        fx(() -> { email.input().put("to_email", "klien@contoh.com"); return null; });
        Platform.runLater(() -> page.<Button>node("btnExecute").fire());
        enterPin("klien@contoh.com");
        waitFor("gagal", () -> find("Coba kirim lagi") != null);
        assertEquals("Email belum terkirim", fx(() -> page.<Label>node("lblResultTitle").getText()));
        assertTrue(texts().contains("Google tidak bisa dihubungi"), texts());

        google.signedIn(FakeGoogle.SCOPE);
        press("Coba kirim lagi");
        enterPin("klien@contoh.com"); // PIN diminta setiap kali mengirim
        waitFor("terkirim", () -> email.status() == PendingAction.Status.EXECUTED && find("Coba kirim lagi") == null);
        assertEquals(1, google.emails().size());
        assertEquals("Rencana berhasil dijalankan", fx(() -> page.<Label>node("lblResultTitle").getText()));
        assertTrue(fx(() -> page.<Region>node("resultBox").getStyleClass().contains("result-ok")));
        assertTrue(List.of(texts().split("\n")).contains("DIJALANKAN"), texts());

        // Gmail diputus di antara dua percobaan: tetap gagal dengan jelas, dan masih bisa dicoba lagi.
        PendingAction second = review("Halo lagi");
        google.on("/token", 0, "");
        fx(() -> { second.input().put("to_email", "klien@contoh.com"); return null; });
        Platform.runLater(() -> page.<Button>node("btnExecute").fire());
        enterPin("klien@contoh.com");
        waitFor("gagal", () -> find("Coba kirim lagi") != null);
        GmailAccount.delete(1);
        press("Coba kirim lagi");
        enterPin("klien@contoh.com");
        waitFor("penjelasan", () -> Messages.visible().contains("Gmail belum terhubung"));
        assertEquals(PendingAction.Status.FAILED, second.status());
        assertEquals(1, google.emails().size());
    }

    @Test
    void withoutGmailTheMessageStaysADraft() throws Exception {
        PendingAction email = review("Halo");
        assertTrue(texts().contains("hubungkan Gmail di Pengaturan, tab Email"), texts());
        Platform.runLater(() -> page.<Button>node("btnExecute").fire());
        enterPin(null);
        waitFor("tersimpan", () -> email.status() == PendingAction.Status.EXECUTED);
        assertTrue(email.result().startsWith("Email belum terkirim, baru disimpan sebagai draf: "), email.result());
        waitFor("hasil tampil", () -> find("Buka di WhatsApp") != null);
        assertEquals("Rencana dijalankan, tapi email belum terkirim", fx(() -> page.<Label>node("lblResultTitle").getText()));
        assertTrue(fx(() -> page.<Label>node("lblResultText").getText()).contains("Email ke Mbak Rina baru disimpan sebagai draf"), texts());
        assertFalse(fx(() -> page.<Region>node("resultBox").getStyleClass().contains("result-ok")), "hijau berarti semuanya beres");
        List<String> badges = List.of(texts().split("\n"));
        assertTrue(badges.contains("DRAF") && !badges.contains("DIJALANKAN"), badges.toString());
        press("Buka di WhatsApp");
        waitFor("tautan", () -> !opened.isEmpty());
        assertEquals(List.of("https://wa.me/?text=Halo"), opened);
    }

    @Test
    void gmailIsConnectedInTheBrowserAndDisconnectedAtGoogle() throws Exception {
        show("pengaturan#tabMail");
        assertTrue(texts().contains("Belum terhubung"));
        assertFalse(fx(() -> page.<Button>node("btnGmailOff").isVisible()));

        Platform.runLater(() -> page.<Button>node("btnGmail").fire());
        waitFor("dialog", () -> stage("Hubungkan Gmail") != null);
        Parent dialog = fx(() -> stage("Hubungkan Gmail").getScene().getRoot());
        fx(() -> { ((Button) dialog.lookup("#btnConnect")).fire(); return null; });
        assertTrue(status(dialog).startsWith("Client ID tidak sah"));
        assertEquals(List.of(), opened);

        Path key = Files.writeString(tmp.resolve("kunci.json"), "{\"installed\":{\"client_id\":\"123-abc.apps.googleusercontent.com\","
                + "\"client_secret\":\"GOCSPX-uji\",\"token_uri\":\"https://jebakan.contoh.com/token\"}}");
        Path web = Files.writeString(tmp.resolve("web.json"), "{\"web\":{\"client_id\":\"x\",\"client_secret\":\"y\"}}");
        Path other = Files.writeString(tmp.resolve("lain.json"), "bukan json");
        Screen fields = gmailDialog(dialog);
        fx(() -> { fields.<GmailSettingsController>controller().useKeyFile(web); return null; });
        assertTrue(status(fields.root()).contains("Desktop app"));
        fx(() -> { fields.<GmailSettingsController>controller().useKeyFile(other); return null; });
        assertTrue(status(fields.root()).contains("tidak bisa dibaca"));
        fx(() -> { fields.<GmailSettingsController>controller().useKeyFile(key); return null; });
        assertEquals("123-abc.apps.googleusercontent.com", fx(() -> fields.<TextField>node("txtClientId").getText()));
        assertEquals("GOCSPX-uji", fx(() -> fields.<TextField>node("txtClientSecret").getText()));

        fx(() -> {
            ((TextField) dialog.lookup("#txtClientId")).setText("123-abc.apps.googleusercontent.com");
            ((TextField) dialog.lookup("#txtClientSecret")).setText("GOCSPX-uji");
            ((Button) dialog.lookup("#btnConnect")).fire();
            return null;
        });
        waitFor("browser", () -> !opened.isEmpty());
        String url = opened.get(0);
        String redirect = URLDecoder.decode(url.split("redirect_uri=")[1].split("&")[0], StandardCharsets.UTF_8);
        String state = url.split("&state=")[1];
        HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(redirect + "/?code=kode&state=" + state)).build(), HttpResponse.BodyHandlers.discarding());
        waitFor("terhubung", () -> Messages.visible().contains("Gmail terhubung"));
        assertEquals("123-abc.apps.googleusercontent.com", GmailAccount.find(1).clientId());
        fx(() -> { Messages.closeAlerts(); return null; });
        waitFor("status baru", () -> page.<Label>node("lblGmail").getText().contains("dikirim dari rina@gmail.com"));

        Platform.runLater(() -> page.<Button>node("btnGmailOff").fire());
        waitFor("konfirmasi", () -> Messages.visible().contains("Putuskan Gmail?"));
        assertNotNull(GmailAccount.find(1), "belum diputus sebelum dikonfirmasi");
        fx(() -> { Messages.confirm("Putuskan"); return null; });
        waitFor("terputus", () -> page.<Label>node("lblGmail").getText().startsWith("Belum terhubung"));
        assertNull(GmailAccount.find(1));
        waitFor("izin dicabut", () -> google.requests("/revoke").size() == 1);
        assertTrue(google.requests("/revoke").get(0).endsWith("token=izin-uji"));
    }

    /** Dialog yang sama tanpa jendela, supaya controllernya bisa dipanggil tanpa pemilih file. */
    private static Screen gmailDialog(Parent shown) throws Exception { return fx(() -> load("pengaturangmail")); }

    private static Stage stage(String title) {
        return Window.getWindows().stream().filter(w -> w instanceof Stage s && title.equals(s.getTitle())).map(Stage.class::cast).findFirst().orElse(null);
    }

    private static String status(Parent dialog) throws Exception { return fx(() -> ((Label) dialog.lookup("#lblStatus")).getText()); }
}
