package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FakeGoogle;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.util.Browser;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.PinService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static com.rplbo.ukdw.todolistfix.controller.FormDialogs.*;
import static org.junit.jupiter.api.Assertions.*;

/** Seperti pengguna: membuka proyek, mengurus tugas, status, revisi, dan klien tanpa menjalankan agen. */
class ProjectPageTest {

    private static final LocalDate TODAY = LocalDate.now();

    @TempDir
    Path tmp;
    private final List<String> opened = new CopyOnWriteArrayList<>();
    private FakeGoogle google;
    private Stage window;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        google = new FakeGoogle();
        Browser.openWithForTests(opened::add);
        AgentSession.configure(null, () -> new PlanExecutor(DatabaseUtil::getConnection, tmp.resolve("out"), PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4)));
        PinService.setPin(1, "123456");
        sql("INSERT INTO users (id, username, password) VALUES (2, 'budi', 'x')");
        sql("INSERT INTO kategori (id, nama_kategori, deskripsi, user_id, client_name, fee, revisi_kuota) VALUES "
                + "(1, 'Branding', 'Logo dan warna', 1, 'Kopi Senja', 2000000, 2), (2, 'Milik Budi', '', 2, 'Rahasia', 1, 1)");
        sql("INSERT INTO task (id, judul, prioritas, idUser, kategori_id, deadline, progress, estimasi_jam) VALUES "
                + "(1, 'Logo', 0, 1, 1, '" + TODAY.plusDays(3) + "T17:00', 'Belum Selesai', 4), "
                + "(2, 'Riset', 0, 1, 1, '" + TODAY.plusDays(1) + "T17:00', NULL, 2), "
                + "(3, 'Brief', 0, 1, 1, '" + TODAY.minusDays(3) + "T17:00', 'Selesai', 1)");
        window = fx(() -> {
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(), 1093, 576));
            stage.setOpacity(0);
            stage.show();
            useMainWindow(stage);
            return stage;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        Browser.openWithForTests(null);
        SessionHelper.setCurrentUser(-1);
        if (google == null) return; // tanpa layar, setUp dilewati tetapi tearDown tetap berjalan
        google.close();
        fx(() -> {
            useMainWindow(null);
            List.copyOf(Window.getWindows()).forEach(Window::hide);
            AgentSession.configure(null, null);
            AgentSession.clear();
            return null;
        });
    }

    // ---- membaca dan menekan seperti pengguna

    private Parent root() { return window.getScene().getRoot(); }

    @SuppressWarnings("unchecked")
    private <T extends Node> T node(String id) {
        T node = (T) root().lookup("#" + id);
        if (node == null) throw new AssertionError(id + " tidak ada di halaman ini");
        return node;
    }

    private String text(String id) throws Exception { return fx(() -> ((Labeled) node(id)).getText()); }

    private void openProject(int id) throws Exception {
        fx(() -> {
            ProjectController.open(id);
            root().applyCss();
            root().layout();
            return null;
        });
    }

    /** Lewat runLater, karena tombolnya bisa membuka dialog yang menunggu jawaban. */
    private void press(String id) throws Exception {
        waitFor(id, () -> root().lookup("#" + id) != null && !root().lookup("#" + id).isDisabled());
        Platform.runLater(() -> ((ButtonBase) node(id)).fire());
        fx(() -> null);
    }

    private void pressInRow(String task, String button) throws Exception {
        fx(() -> {
            root().applyCss();
            root().layout();
            all(root(), javafx.scene.control.TableRow.class).stream()
                    .filter(r -> r.getItem() instanceof com.rplbo.ukdw.todolistfix.model.Task t && t.getJudul().equals(task))
                    .flatMap(r -> all(r, Button.class).stream()).filter(b -> button.equals(b.getText())).findFirst().orElseThrow().fire();
            return null;
        });
    }

    private void answer(String title, String button) throws Exception {
        waitFor(title, () -> Messages.visible().contains(title));
        fx(() -> { Messages.confirm(button); return null; });
        waitFor(title + " tertutup", () -> !Messages.visible().contains(title));
    }

    private static String stored(String column) throws Exception {
        try (var c = DatabaseUtil.getConnection(); var st = c.createStatement(); var rs = st.executeQuery("SELECT " + column + " FROM kategori WHERE id = 1")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static void enterPin(String expected) throws Exception {
        DialogPane pin = dialog("Masukkan PIN");
        String header = fx(() -> String.join(" ", all(pin.getHeader(), Label.class).stream().map(Label::getText).toList()));
        assertTrue(header.contains(expected), header);
        submit(pin, "pinField", "123456");
    }

    // ---- tugas

    @Test
    void tasksAreFinishedAndRestoredHere() throws Exception {
        openProject(1);
        assertEquals("Branding", text("lblProjectName"));
        assertEquals("Fee Rp2.000.000, belum dibayar", text("lblFee"));
        assertEquals("1 dari 3 selesai", text("lblProgress"));
        assertEquals("Sisa 6 jam, deadline terdekat " + DateText.date(TODAY.plusDays(1)), text("lblProgressSub"));
        assertEquals(List.of("Riset", "Logo", "Brief"), fx(() -> this.<TableView<com.rplbo.ukdw.todolistfix.model.Task>>node("tabell").getItems().stream()
                .map(com.rplbo.ukdw.todolistfix.model.Task::getJudul).toList()));

        pressInRow("Riset", "Selesai");
        assertEquals("2 dari 3 selesai", text("lblProgress"));
        assertEquals("\"Riset\" ditandai selesai.", text("lblNotice"));
        press("btnNotice"); // Urungkan
        assertEquals("1 dari 3 selesai", text("lblProgress"));
        assertFalse(fx(() -> node("noticeBar").isVisible()));

        pressInRow("Brief", "Kembalikan");
        assertEquals("0 dari 3 selesai", text("lblProgress"));
        for (String task : List.of("Riset", "Logo", "Brief")) pressInRow(task, "Selesai");
        assertEquals("Semua tugas selesai. Ubah status bila proyeknya sudah diserahkan.", text("lblProgressSub"));
        assertEquals(3, count("SELECT COUNT(*) FROM task WHERE progress = 'Selesai'"));
    }

    @Test
    void aNewTaskStartsInThisProjectAndReturnsToIt() throws Exception {
        sql("INSERT INTO kategori (id, nama_kategori, user_id) VALUES (3, 'Lain', 1)");
        openProject(1);
        press("btnAddTask");
        assertEquals("Branding", fx(() -> this.<ComboBox<Kategori>>node("kategoriComboBox").getValue().getNamaKategori()));
        press("btnKmb1");
        assertEquals("Tugas (3)", text("lblTasks"));

        press("btnAddTask");
        fx(() -> {
            this.<TextField>node("txtJudulTugas").setText("Kartu nama");
            this.<DatePicker>node("pickDL").setValue(TODAY.plusDays(5));
            this.<TextField>node("txtEstimasiJam").setText("3");
            return null;
        });
        press("btnSmp1");
        waitFor("tersimpan", () -> Messages.visible().contains("Tugas ditambahkan"));
        fx(() -> { Messages.closeAlerts(); return null; });
        waitFor("kembali ke proyek", () -> root().lookup("#lblTasks") != null);
        assertEquals("Tugas (4)", text("lblTasks"));
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE judul = 'Kartu nama' AND kategori_id = 1"));

        // Dari Semua Tugas tidak ada proyek yang terpilih, dan kembalinya ke Semua Tugas.
        fx(() -> { ShellSupport.go("tambahtugas", "Tambah Tugas Baru"); return null; });
        assertNull(fx(() -> this.<ComboBox<Kategori>>node("kategoriComboBox").getValue()));
        press("btnKmb1");
        assertTrue(fx(() -> root().lookup("#btnTambahTugas") != null));
    }

    // ---- status dan fee

    private String[] dashboardFee() throws Exception {
        fx(() -> { ShellSupport.home(); return null; });
        return new String[]{text("lblKpiFee"), text("lblKpiFeeSub")};
    }

    @Test
    void theFeeStaysOnTheDashboardUntilItIsPaid() throws Exception {
        assertArrayEquals(new String[]{"Rp 2 jt", "1 proyek berjalan"}, dashboardFee());
        openProject(1);
        press("btnFinished");
        answer("Tandai proyek selesai?", "Batal");
        assertTrue(fx(() -> this.<ToggleButton>node("btnRunning").isSelected()), "batal mengembalikan tombolnya");
        assertNull(stored("status"));

        press("btnFinished");
        waitFor("jumlah tugas", () -> Messages.visible().contains("2 tugas belum selesai"));
        answer("Tandai proyek selesai?", "Tandai selesai");
        assertEquals("Selesai", stored("status"));
        assertEquals("Fee Rp2.000.000, belum dibayar", text("lblFee"));
        sql("UPDATE task SET progress = 'Selesai'");
        assertArrayEquals(new String[]{"Rp 2 jt", "0 proyek berjalan · 1 selesai"}, dashboardFee());

        openProject(1);
        press("btnPaid");
        answer("Tandai proyek lunas?", "Batal");
        assertEquals("Selesai", stored("status"));
        assertTrue(fx(() -> this.<ToggleButton>node("btnFinished").isSelected()), "batal mengembalikan tombolnya");
        press("btnPaid");
        answer("Tandai proyek lunas?", "Tandai lunas");
        assertEquals("Lunas", stored("status"));
        assertEquals("Fee Rp2.000.000, sudah dibayar", text("lblFee"));
        assertFalse(fx(() -> node("btnNotice").isVisible()), "lunas tidak bisa diurungkan");
        press("btnPaid"); // menekan status yang sama tidak mengosongkan pilihan
        assertTrue(fx(() -> this.<ToggleButton>node("btnPaid").isSelected()));
        assertEquals("Semua proyek sudah lunas", dashboardFee()[1]);
    }

    private List<String> statusChoices() throws Exception {
        return fx(() -> List.of("btnRunning", "btnFinished", "btnPaid").stream().filter(id -> node(id).isVisible()).toList());
    }

    /** Berjalan, lalu Selesai yang masih bisa kembali, lalu Lunas yang terkunci. */
    @Test
    void onlyTheNextStatusesAreOffered() throws Exception {
        openProject(1);
        assertEquals(List.of("btnRunning", "btnFinished"), statusChoices());
        sql("UPDATE kategori SET status = 'Selesai' WHERE id = 1");
        openProject(1);
        assertEquals(List.of("btnRunning", "btnFinished", "btnPaid"), statusChoices());
        press("btnRunning");
        assertNull(stored("status"));
        assertEquals(List.of("btnRunning", "btnFinished"), statusChoices());
        press("btnNotice"); // Urungkan
        assertEquals("Selesai", stored("status"));
        sql("UPDATE kategori SET status = 'Lunas' WHERE id = 1");
        openProject(1);
        assertEquals(List.of("btnPaid"), statusChoices());
    }

    // ---- revisi

    @Test
    void revisionsAreCountedAgainstTheQuota() throws Exception {
        openProject(1);
        assertEquals("0 dari 2 terpakai", text("lblRevision"));
        assertTrue(fx(() -> node("btnRevisionLess").isDisabled()));
        press("btnRevision");
        assertEquals("Sisa 1 revisi.", text("lblRevisionSub"));
        press("btnRevision");
        assertEquals("2 dari 2 terpakai", text("lblRevision"));
        assertEquals("Kuota habis. Revisi berikutnya di luar kesepakatan.", text("lblRevisionSub"));
        assertTrue(fx(() -> node("lblRevision").getStyleClass().contains("value-alert")));

        press("btnRevision");
        answer("Kuota revisi sudah habis", "Batal");
        assertEquals("2", stored("revisi_terpakai"));
        press("btnRevision");
        answer("Kuota revisi sudah habis", "Tetap catat");
        assertEquals("1 revisi di luar kuota.", text("lblRevisionSub"));
        press("btnRevisionLess");
        assertEquals("2", stored("revisi_terpakai"));

        sql("UPDATE kategori SET revisi_kuota = NULL, revisi_terpakai = NULL WHERE id = 1");
        openProject(1);
        press("btnRevision");
        assertEquals("1 dicatat", text("lblRevision"));
    }

    // ---- klien

    @Test
    void theContactIsCheckedAndUsedInTheNextMessage() throws Exception {
        openProject(1);
        assertEquals("Email dan WhatsApp belum diisi", text("lblContact"));
        press("btnContact");
        DialogPane contact = dialog("Kontak klien");
        assertTrue(submit(contact, "contactEmail", "bukan alamat").startsWith("Email tidak sah"));
        assertTrue(submit(contact, "contactEmail", "rina@contoh.com", "contactWhatsapp", "123").startsWith("Nomor WhatsApp tidak sah"));
        assertNull(stored("client_email"));
        submit(contact, "contactWhatsapp", "0812-3456-7890");
        waitFor("kontak tampil", () -> "rina@contoh.com · 0812-3456-7890".equals(((Label) node("lblContact")).getText()));

        press("btnMessage");
        DialogPane message = dialog("Tulis pesan");
        assertEquals(List.of("Kopi Senja", "Branding", "rina@contoh.com", "0812-3456-7890", "Halo Kopi Senja,\n\n"), fx(() ->
                Stream.of("messageName", "messageSubject", "messageEmail", "messageWhatsapp", "messageBody")
                        .map(id -> ((javafx.scene.control.TextInputControl) message.lookup("#" + id)).getText()).toList()));
    }

    private DialogPane writeMessage(String email, String body) throws Exception {
        openProject(1);
        press("btnMessage");
        DialogPane message = dialog("Tulis pesan");
        fx(() -> {
            ((TextField) message.lookup("#messageEmail")).setText(email);
            ((TextArea) message.lookup("#messageBody")).setText(body);
            return null;
        });
        return message;
    }

    /** Tidak menunggu di FX thread, karena tombolnya membuka dialog PIN. */
    private static void submitLater(DialogPane dialog) { Platform.runLater(() -> button(dialog, ButtonBar.ButtonData.OK_DONE).fire()); }

    @Test
    void anEmailIsSentOnlyAfterThePin() throws Exception {
        new GmailAccount("rina@gmail.com", "klien-uji", "kunci-uji", "izin-uji").save(1);
        DialogPane message = writeMessage("klien@contoh.com", "Draf pertama");
        assertEquals("Kirim email", fx(() -> button(message, ButtonBar.ButtonData.OK_DONE).getText()));
        assertEquals("Setelah PIN dimasukkan, langsung terkirim dari rina@gmail.com dan tidak bisa ditarik.", fx(() -> ((Label) message.lookup("#messageDelivery")).getText()));

        submitLater(message);
        DialogPane pin = dialog("Masukkan PIN");
        fx(() -> { button(pin, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });
        waitFor("PIN tertutup", () -> find("Masukkan PIN") == null);
        assertEquals(0, google.emails().size(), "PIN dibatalkan");
        assertEquals("", fx(() -> message(message)));

        fx(() -> { ((TextArea) message.lookup("#messageBody")).setText("Teks hasil edit"); return null; });
        submitLater(message);
        enterPin("langsung terkirim ke klien@contoh.com");
        waitFor("dialog tertutup", () -> find("Tulis pesan") == null);
        assertEquals(List.of("Teks hasil edit"), google.emails().stream().map(FakeGoogle::body).toList());
        waitFor("pemberitahuan", () -> "Email terkirim ke klien@contoh.com.".equals(((Label) node("lblNotice")).getText()));
        assertEquals(1, count("SELECT COUNT(*) FROM agent_log WHERE tool_name = 'draft_client_email' AND status = 'EXECUTED'"));
        assertEquals("klien@contoh.com", text("lblContact"));
    }

    /** Nama penerimanya boleh berbeda dari nama klien, dan nama proyeknya boleh kembar: proyeknya sudah pasti. */
    @Test
    void newContactsAreKeptEvenWhenTheEmailFails() throws Exception {
        sql("INSERT INTO kategori (id, nama_kategori, user_id, client_name) VALUES (9, 'Branding', 1, 'Kopi Senja')");
        new GmailAccount("rina@gmail.com", "klien-uji", "kunci-uji", "izin-uji").save(1);
        google.on("/token", 0, "");
        DialogPane message = writeMessage("klien@contoh.com", "Halo");
        fx(() -> { ((TextField) message.lookup("#messageName")).setText("Mas Dimas"); return null; });
        submitLater(message);
        enterPin("klien@contoh.com");
        waitFor("penjelasan", () -> message(message).contains("Google tidak bisa dihubungi"));
        fx(() -> {
            ((TextField) message.lookup("#messageWhatsapp")).setText("0812-3456-7890");
            ((Button) message.lookup("#messageOpenWhatsapp")).fire();
            button(message, ButtonBar.ButtonData.CANCEL_CLOSE).fire();
            return null;
        });
        waitFor("kontak tampil", () -> "klien@contoh.com · 0812-3456-7890".equals(((Label) node("lblContact")).getText()));
        assertEquals(1, count("SELECT COUNT(*) FROM kategori WHERE client_email IS NOT NULL OR client_whatsapp IS NOT NULL"), "proyek kembarannya tetap kosong");
    }

    @Test
    void aFailedEmailKeepsTheTextForAnotherTry() throws Exception {
        DialogPane message = writeMessage("klien@contoh.com", "Pesan panjang yang tidak boleh hilang");
        assertTrue(submit(message).startsWith("Gmail belum terhubung."), "tanpa Gmail, PIN belum diminta");
        new GmailAccount("rina@gmail.com", "klien-uji", "kunci-uji", "izin-uji").save(1);
        google.on("/token", 0, "");
        submitLater(message);
        enterPin("klien@contoh.com");
        waitFor("penjelasan", () -> message(message).contains("Google tidak bisa dihubungi"));
        assertEquals("Pesan panjang yang tidak boleh hilang", fx(() -> ((TextArea) message.lookup("#messageBody")).getText()));
        assertFalse(fx(() -> button(message, ButtonBar.ButtonData.OK_DONE).isDisabled()));

        google.signedIn(FakeGoogle.SCOPE);
        submitLater(message);
        enterPin("klien@contoh.com");
        waitFor("dialog tertutup", () -> find("Tulis pesan") == null);
        assertEquals(1, google.emails().size());
    }

    @Test
    void whatsAppOpensWithTheTextAndSendsNothing() throws Exception {
        DialogPane message = writeMessage("", "");
        assertEquals("Simpan draf", fx(() -> button(message, ButtonBar.ButtonData.OK_DONE).getText()));
        Button whatsApp = fx(() -> (Button) message.lookup("#messageOpenWhatsapp"));
        fx(() -> { whatsApp.fire(); return null; });
        assertEquals("Tulis pesannya dulu.", fx(() -> message(message)));
        fx(() -> {
            ((TextArea) message.lookup("#messageBody")).setText("Halo & siap");
            ((TextField) message.lookup("#messageWhatsapp")).setText("123");
            whatsApp.fire();
            return null;
        });
        assertTrue(fx(() -> message(message)).startsWith("Nomor WhatsApp tidak sah"));
        assertEquals(List.of(), opened);
        fx(() -> {
            ((TextField) message.lookup("#messageWhatsapp")).setText("0812-3456-7890");
            whatsApp.fire();
            return null;
        });
        assertEquals(List.of("https://wa.me/6281234567890?text=Halo%20%26%20siap"), opened);
        assertEquals(0, google.emails().size());

        submitLater(message);
        enterPin("Draf email ke Kopi Senja");
        waitFor("tersimpan", () -> find("Tulis pesan") == null && "Email belum terkirim, baru disimpan sebagai draf.".equals(((Label) node("lblNotice")).getText()));
        assertEquals("Buka file", text("btnNotice"));
    }

    @Test
    void aQuotationIsMadeWithoutTheAgent() throws Exception {
        PendingAction waiting = new PendingAction(1, PinnacleTools.registry().get("create_project").orElseThrow(), Map.of("name", "Dari agen"), "");
        fx(() -> AgentSession.finishRun(AgentSession.startRun(), new AgentRunResult("r1", AgentRunResult.Status.COMPLETED, "ok", List.of(waiting), 1, 2, 10, null)));
        openProject(1);

        press("btnQuotation"); // belum punya profil penawaran, jadi profilnya diisi dulu
        DialogPane profile = dialog("Profil penawaran");
        fx(() -> { button(profile, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });
        waitFor("tertutup", () -> find("Profil penawaran") == null);
        assertNull(fx(() -> find("Buat penawaran")));

        fillQuotationProfile();
        press("btnQuotation");
        DialogPane form = dialog("Buat penawaran");
        submitLater(form);
        enterPin("Penawaran untuk Kopi Senja (Branding), total Rp2.050.000 termasuk Pajak Uji");
        waitFor("tersimpan", () -> find("Buat penawaran") == null && node("noticeBar").isVisible());
        assertEquals("Buka file", text("btnNotice"));
        List<Path> files;
        try (Stream<Path> out = Files.list(tmp.resolve("out"))) { files = out.toList(); }
        assertEquals(1, files.size());
        String html = Files.readString(files.get(0));
        assertTrue(html.contains("Kopi Senja") && html.contains("Rp2.000.000") && html.contains("Termasuk 2 kali revisi."), html);

        assertSame(waiting, AgentSession.lastResult().pendingActions().get(0), "rencana agen yang menunggu tidak tergantikan");
        assertFalse(AgentSession.isExecuted());
        fx(() -> { ShellSupport.activity(); return null; });
        assertEquals("0 rencana agen", text("lblCountRuns"));
        assertTrue(fx(() -> all(root(), Label.class).stream().anyMatch(l -> "Dari halaman Proyek".equals(l.getText()))));
    }

    @Test
    void aQuotationWithoutAFeeAsksForThePrice() throws Exception {
        fillQuotationProfile();
        sql("UPDATE kategori SET fee = NULL, client_name = NULL WHERE id = 1");
        openProject(1);
        press("btnQuotation");
        DialogPane form = dialog("Buat penawaran");
        assertTrue(submit(form).contains("nominal harus angka lebih dari 0"), fx(() -> message(form)));
        assertNull(fx(() -> find("Masukkan PIN")));
    }

    // ---- membuka proyek

    @Test
    void aProjectOpensFromTheListAndTheDashboard() throws Exception {
        fx(() -> { ShellSupport.categories(); return null; });
        press("btnBukaKategori");
        waitFor("petunjuk", () -> Messages.visible().contains("Pilih proyek dulu"));
        fx(() -> { Messages.closeAlerts(); return null; });
        fx(() -> {
            TableView<Kategori> table = node("tabell");
            assertEquals(1, table.getItems().size());
            table.getSelectionModel().select(0);
            Event.fireEvent(table, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            return null;
        });
        assertEquals("Branding", text("lblProjectName"));

        fx(() -> { ShellSupport.home(); return null; });
        fx(() -> {
            Node row = all(root(), Node.class).stream().filter(n -> "Buka proyek Branding".equals(n.getAccessibleText())).findFirst().orElseThrow();
            Event.fireEvent(row, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            return null;
        });
        assertEquals("Branding", text("lblProjectName"));
    }

    /** Kartu di papan memakai pilihan yang sama dengan tabel, jadi tombol di atasnya berlaku untuk keduanya. */
    @Test
    void theBoardShowsProjectsByStatusAndOpensThem() throws Exception {
        sql("INSERT INTO kategori (id, nama_kategori, user_id, fee, status) VALUES (50, 'Sudah dibayar', 1, 1000000, 'Lunas')");
        fx(() -> { ShellSupport.categories(); return null; });
        assertEquals(List.of(1, 0, 1), fx(() -> root().lookupAll(".board-column").stream()
                .map(column -> column.lookupAll(".board-card").size()).toList()));

        fx(() -> {
            Node card = root().lookupAll(".board-card").stream().filter(n -> n.getAccessibleText().contains("Sudah dibayar")).findFirst().orElseThrow();
            Event.fireEvent(card, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false));
            assertEquals("Proyek Sudah dibayar, dipilih", card.getAccessibleText());
            assertEquals(1, root().lookupAll(".board-card.chosen").size());
            return null;
        });
        press("btnBukaKategori");
        assertEquals("Sudah dibayar", text("lblProjectName"));

        fx(() -> { ShellSupport.categories(); return null; });
        fx(() -> {
            Node card = root().lookup(".board-card");
            for (int i = 0; i < 2; i++) Event.fireEvent(card, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            return null;
        });
        assertEquals("Branding", text("lblProjectName"));
    }

    @Test
    void anotherAccountsProjectStaysClosed() throws Exception {
        openProject(2);
        assertEquals("Proyek", text("lblProjectName"));
        assertFalse(fx(() -> node("paneProject").isVisible()));
        assertTrue(fx(() -> node("paneMissing").isVisible()));
        assertFalse(fx(() -> all(root(), Label.class).stream().anyMatch(l -> l.isVisible() && ("" + l.getText()).contains("Rahasia"))));
    }
}
