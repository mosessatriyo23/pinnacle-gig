package com.rplbo.ukdw.todolistfix.agent;

import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static com.rplbo.ukdw.todolistfix.agent.ScriptedSender.toolUse;
import static org.junit.jupiter.api.Assertions.*;

/** F-27: penawaran bisa langsung dikirim ke klien, dan identitas serta pajaknya hanya dari pengguna. */
class QuotationTest {

    private static final String QUOTE = "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding\",\"items\":["
            + "{\"description\":\"Logo\",\"amount\":1200000},{\"description\":\"5 feed IG\",\"amount\":800000}]%s}";
    private static final QuotationProfile PROFILE = new QuotationProfile("Studio Rina", "rina@example.com",
            "Bank Contoh 000-111 a.n. Rina", "50% di awal, 50% setelah selesai", 14, null, null);

    @TempDir
    Path tmp;
    private String url;
    private ScriptedSender claude;

    @BeforeEach
    void setUp() throws Exception {
        url = "jdbc:sqlite:" + tmp.resolve("penawaran.sqlite").toString().replace('\\', '/');
        try (Connection c = conn(); Statement st = c.createStatement()) {
            DatabaseUtil.initializeDatabase(c);
            st.execute("INSERT INTO users (id, username, password) VALUES (1, 'rina', 'x'), (2, 'budi', 'x')");
        }
    }

    private Connection conn() throws SQLException { return DatabaseUtil.open(url); }

    private void save(QuotationProfile profile, int userId) throws SQLException {
        try (Connection c = conn()) { profile.save(c, userId); }
    }

    private PlanExecutor executor() { return new PlanExecutor(this::conn, tmp.resolve("out"), PinnacleTools.registry()); }

    private AgentRunResult propose(int userId, String extra) {
        claude = new ScriptedSender().reply("tool_use", "[" + toolUse("q1", "generate_quotation", QUOTE.formatted(extra)) + "]")
                .reply("end_turn", "[{\"type\":\"text\",\"text\":\"ok\"}]");
        return new AgentOrchestrator(claude, PinnacleTools.registry(), this::conn, "uji", tmp.resolve("out"))
                .run("brief", userId, LocalDate.of(2027, 1, 4), null);
    }

    /** Menyetujui dan menjalankan satu penawaran, lalu mengembalikan isi dokumennya. */
    private String document(int userId, String extra) throws Exception {
        AgentRunResult run = propose(userId, extra);
        run.pendingActions().forEach(PendingAction::approve);
        assertTrue(executor().execute(run.runId(), run.pendingActions(), userId, true), run.pendingActions().toString());
        String result = run.pendingActions().get(0).result();
        return Files.readString(Path.of(result.substring(result.indexOf(": ") + 2)));
    }

    private static void assertContains(String html, String... parts) {
        for (String part : parts) assertTrue(html.contains(part), part + " tidak ada di: " + html);
    }

    @Test
    void theDocumentIsReadyToSend() throws Exception {
        save(PROFILE, 1);
        String html = document(1, "");
        LocalDate today = LocalDate.now();
        assertContains(html, "Studio Rina", "rina@example.com", "Kopi Senja", "Branding", "Logo", "Rp1.200.000", "5 feed IG", "Rp800.000", "Rp2.000.000",
                "Q-" + today.format(DateTimeFormatter.BASIC_ISO_DATE) + "-001", DateText.date(today), DateText.date(today.plusDays(14)),
                "50% di awal, 50% setelah selesai", "Bank Contoh 000-111 a.n. Rina");
        assertFalse(html.contains("null") || html.contains("Subtotal"), html);
    }

    @Test
    void whatTheBriefSaysWinsOverTheProfile() throws Exception {
        save(PROFILE, 1);
        String html = document(1, ",\"valid_until\":\"2099-02-01\",\"payment_terms\":\"Lunas di awal\",\"notes\":\"2x revisi\"");
        assertContains(html, "1 Feb 2099", "Lunas di awal", "2x revisi");
        assertFalse(html.contains("50% di awal"), html);
    }

    @Test
    void taxComesOnlyFromTheProfileAndEveryTotalAgrees() throws Exception {
        save(new QuotationProfile("Studio Rina", "rina@example.com", null, "Lunas", 7, "Pajak Uji", 2.5), 1);
        AgentRunResult run = propose(1, "");
        assertTrue(run.pendingActions().get(0).summary().endsWith("total Rp2.050.000 termasuk Pajak Uji 2,5%"), run.pendingActions().get(0).summary());
        String html = document(1, "");
        assertContains(html, "Subtotal", "Rp2.000.000", "Pajak Uji 2,5%", "Rp50.000", "Rp2.050.000");
        assertFalse(html.contains("Pembayaran ke"), "rekening kosong tidak ditampilkan");
        AgentTool tool = PinnacleTools.registry().get("generate_quotation").orElseThrow();
        assertTrue(tool.properties().keySet().stream().noneMatch(k -> k.contains("tax")), "agen tidak bisa mengisi pajak");
    }

    @Test
    void numbersNeverRepeatWithinAnAccount() throws Exception {
        save(PROFILE, 1);
        save(new QuotationProfile("Budi", "budi@example.com", null, "Lunas", 7, null, null), 2);
        assertContains(document(1, ""), "-001<");
        save(new QuotationProfile("Studio Rina Baru", "rina@example.com", null, "Lunas", 7, null, null), 1);
        assertContains(document(1, ""), "-002<", "Studio Rina Baru");
        assertContains(document(2, ""), "-001<", "Budi");
    }

    @Test
    void withoutAProfileThePlanWaitsAndNothingRuns() throws Exception {
        AgentRunResult run = propose(1, "");
        assertEquals(1, run.pendingActions().size(), "agen tetap boleh mengusulkan");
        run.pendingActions().forEach(PendingAction::approve);
        List<String> problems = executor().validate(run.pendingActions(), 1);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).contains("Isi profil penawaran dulu"), problems.get(0));
        assertThrows(PlanValidationException.class, () -> executor().execute(run.runId(), run.pendingActions(), 1, true));
        assertFalse(Files.exists(tmp.resolve("out")));

        save(PROFILE, 1);
        assertEquals(List.of(), executor().validate(run.pendingActions(), 1));
    }

    @Test
    void textFromTheBriefAndTheProfileCannotInjectHtml() throws Exception {
        String attack = "<img src=x onerror=alert(1)>";
        save(new QuotationProfile("A&B " + attack, attack, attack, attack, 7, attack, 1.0), 1);
        String html = document(1, ",\"notes\":\"</p><script>x</script>\"");
        assertFalse(html.contains("<img") || html.contains("<script"), html);
        assertContains(html, "A&amp;B &lt;img", "&lt;script&gt;");
    }

    /** Identitas dan rekening tidak ikut ke Claude; hanya total dan pajaknya, supaya draf email memakai angka yang sama. */
    @Test
    void theProfileIsNotSentToClaude() throws Exception {
        save(PROFILE, 1);
        propose(1, "");
        String sent = String.valueOf(claude.requests.get(1)._body());
        assertTrue(sent.contains("Rp2.000.000"), "ringkasan usulan dikirim balik");
        for (String secret : List.of("Studio Rina", "rina@example.com", "000-111")) assertFalse(sent.contains(secret), secret);
    }

    /** Database dari versi sebelum 4.1 belum punya tabel profil. */
    @Test
    void olderDatabasesGainAnEmptyProfile() throws Exception {
        try (Connection c = conn(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE quotation_profile");
            st.execute("INSERT INTO task (judul, idUser) VALUES ('Tugas lama', 1)");
            DatabaseUtil.initializeDatabase(c);
            assertNull(QuotationProfile.find(c, 1));
            assertTrue(st.executeQuery("SELECT 1 FROM task WHERE judul = 'Tugas lama'").next());
        }
        save(PROFILE, 1);
        try (Connection c = conn()) { assertEquals(PROFILE, QuotationProfile.find(c, 1)); }
    }
}
