package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentEvent;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.ScriptedSender;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static com.rplbo.ukdw.todolistfix.agent.ScriptedSender.toolUse;
import static org.junit.jupiter.api.Assertions.*;

/** N-19, N-21, F-26: layar agen berbicara dengan bahasa pengguna, bukan bahasa program. */
class AgentLanguageTest {

    /** JSON, nama tool, tanggal YYYY-MM-DD, "id 5", istilah teknis, dan nama bulan bahasa Inggris. */
    private static final Pattern TECHNICAL = Pattern.compile("[{}\\[\\]]|\\b[a-z]+_[a-z]+|\\d{4}-\\d{2}-\\d{2}|\\bid \\d+"
            + "|(?i:\\b(tool|iterasi|approve|undo|tasks?|run|external|write|parsial|eksekusi|argumen|true|false)\\b)"
            + "|\\b(January|February|March|May|June|July|August|October|December|Dec|Oct|Aug)\\b");
    private static final String REASON = "minggu 11-17 Jan sudah penuh";

    @TempDir
    Path tmp;
    private final Locale original = Locale.getDefault();

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        Locale.setDefault(Locale.US);
        useTemporaryDatabase(tmp);
        sql("INSERT INTO kategori (id, nama_kategori, user_id, client_name) VALUES (1, 'Batik Larasati', 1, 'Larasati')");
        sql("INSERT INTO task (id, judul, kategori_id, idUser, deadline, progress, estimasi_jam) VALUES "
                + "(1, 'Katalog Batik', 1, 1, '2027-01-15T23:59', 'Belum Selesai', 30), "
                + "(2, 'Foto produk', 1, 1, '2027-01-16T23:59', 'Belum Selesai', 12)");
        AgentSession.configure(null, this::executor);
    }

    /** N-28: deadline di contoh brief selalu di masa depan. */
    @Test
    void theExampleBriefNeverGoesStale() {
        assertTrue(AgentController.exampleBrief(LocalDate.of(2026, 12, 29)).contains("sebelum tanggal 19 Januari karena"));
        assertTrue(AgentController.exampleBrief(LocalDate.of(2027, 7, 20)).contains("sebelum tanggal 10 Agustus karena"));
    }

    @AfterEach
    void tearDown() {
        Locale.setDefault(original);
        AgentSession.configure(null, null);
        AgentSession.clear();
        SessionHelper.setCurrentUser(-1);
    }

    private PlanExecutor executor() {
        return new PlanExecutor(DatabaseUtil::getConnection, tmp.resolve("out"), PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4));
    }

    /** Satu run lengkap dengan Claude tiruan: membaca, dua kesalahan agen, lalu empat usulan. */
    private AgentRunResult run() throws Exception {
        String task = "{\"title\":\"Sketsa logo\",\"project_name\":\"Branding\",\"deadline\":\"%s\",\"estimated_hours\":6}";
        ScriptedSender claude = new ScriptedSender()
                .reply("tool_use", "[" + toolUse("t1", "extract_brief", "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding\","
                        + "\"scope\":[\"Logo\"],\"fee\":2000000,\"deadline\":\"2027-01-20\",\"revision_quota\":2,\"notes\":\"Format file belum disebut\"}")
                        + "," + toolUse("t2", "submit_plan", "{\"steps\":[\"Baca brief\",\"Susun tugas sebelum 2027-01-20\"]}")
                        + "," + toolUse("t3", "list_projects", "{}") + "," + toolUse("t4", "list_tasks", "{}")
                        + "," + toolUse("t5", "check_capacity", "{\"start_date\":\"2027-01-11\",\"end_date\":\"2027-01-24\"}") + "]")
                .reply("tool_use", "[" + toolUse("t6", "create_project", "{\"name\":\"Branding\",\"client_name\":\"Kopi Senja\",\"fee\":2000000}")
                        + "," + toolUse("t7", "create_task", task.formatted("20 Jan")) + "," + toolUse("t8", "delete_task", "{\"task_id\":1}")
                        + "," + toolUse("t9", "create_task", task.formatted("2027-01-12"))
                        + "," + toolUse("t10", "reschedule_task", "{\"task_id\":2,\"new_deadline\":\"2027-01-22\",\"reason\":\"" + REASON + "\"}")
                        + "," + toolUse("t11", "generate_quotation", "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding\","
                        + "\"valid_until\":\"2027-02-01\",\"items\":[{\"description\":\"Logo\",\"amount\":2000000}]}") + "]")
                .reply("end_turn", "[{\"type\":\"text\",\"text\":\"Sketsa logo selesai 2027-01-12.\"}]");
        List<AgentEvent> events = new ArrayList<>();
        AgentRunResult result = new AgentOrchestrator(claude, PinnacleTools.registry(), DatabaseUtil::getConnection,
                "claude-opus-5-5", tmp.resolve("out")).run("brief", 1, LocalDate.of(2027, 1, 4), events::add);
        assertEquals(4, result.pendingActions().size());
        fx(() -> {
            long id = AgentSession.startRun();
            events.forEach(e -> AgentSession.addTrace(id, e));
            return AgentSession.finishRun(id, result);
        });
        return result;
    }

    /** Tinggi sekali, supaya semua baris daftar benar-benar digambar. */
    private static Screen tall(String screen) throws Exception { return load(screen, 1536, 4000); }

    private void assertPlain(String screen, String text) {
        // Path file hasil boleh memuat tanggal; itu nama file, bukan kalimat.
        String shown = text.replaceAll(Pattern.quote(tmp.toString()) + "[^|]*", "<file>");
        List<String> found = new ArrayList<>();
        for (String part : shown.split("\\|")) {
            Matcher m = TECHNICAL.matcher(part);
            if (m.find()) found.add(m.group() + " → " + part);
        }
        assertEquals(List.of(), found, "istilah teknis di " + screen);
    }

    @Test
    void theTraceUsesSentencesAndHidesTechnicalDetails() throws Exception {
        run();
        String[] texts = fx(() -> {
            Screen s = tall("agent");
            Node list = s.node("traceList");
            String before = DashboardTest.text(s.root());
            List<ButtonBase> toggles = list.lookupAll(".trace-toggle").stream().map(ButtonBase.class::cast).toList();
            assertEquals(6, toggles.size(), "empat hasil baca dan dua kesalahan punya detail teknis");
            assertTrue(toggles.stream().allMatch(Node::isFocusTraversable), "terjangkau keyboard");
            toggles.forEach(ButtonBase::fire);
            String after = DashboardTest.text(list);
            toggles.forEach(ButtonBase::fire);
            return new String[]{before, after, DashboardTest.text(s.root())};
        });
        assertPlain("jejak agen", texts[0]);
        for (String expected : List.of("Kopi Senja", "20 Jan 2027", "Rp2.000.000", "Format file belum disebut", "Batik Larasati",
                "Katalog Batik", "42 dari 40 jam", "11 langkah")) {
            assertTrue(texts[0].contains(expected), expected + " tidak ada di: " + texts[0]);
        }
        assertTrue(texts[1].contains("list_tasks") && texts[1].contains("\"estimated_hours\"") && texts[1].contains("2027-01-15"), texts[1]);
        assertPlain("jejak agen setelah detail ditutup lagi", texts[2]);
    }

    @Test
    void nothingIsCutOffInTheSmallestWindow() throws Exception {
        run();
        List<String> cut = fx(() -> {
            Screen s = load("agent", 1093, 4000);
            List<String> found = new ArrayList<>(cutOffTexts(s.root()));
            s.root().lookupAll(".trace-row").forEach(row -> found.addAll(cutOffTexts(row)));
            assertEquals(14, s.root().lookupAll(".trace-row").size());
            AgentSession.clear();
            AgentSession.startRun();
            found.addAll(cutOffTexts(load("agent").root()));
            return found;
        });
        assertEquals(List.of(), cut);
    }

    @Test
    void theReviewScreenNamesProblemsAndDatesInPlainLanguage() throws Exception {
        AgentRunResult result = run();
        assertPlain("tinjau rencana tanpa profil", fx(() -> DashboardTest.text(tall("reviewplan").root())));
        fillQuotationProfile();
        String plan = fx(() -> DashboardTest.text(tall("reviewplan").root()));
        assertPlain("tinjau rencana", plan);
        assertTrue(plan.contains("12 Jan 2027") && plan.contains("22 Jan 2027") && plan.contains("1 Feb 2027"), plan);
        assertEquals(2, plan.split(REASON, -1).length, "alasan ditulis sekali: " + plan);

        String problems = fx(() -> {
            Screen s = tall("reviewplan");
            ((javafx.scene.control.CheckBox) s.root().lookupAll(".check-box").iterator().next()).fire(); // tolak proyeknya
            return DashboardTest.text(s.node("problemBox"));
        });
        assertPlain("masalah rencana", problems);
        assertTrue(problems.contains("#2 Buat tugas") && problems.contains("Branding"), problems);

        result.pendingActions().forEach(a -> a.approve());
        assertTrue(executor().execute(result.runId(), result.pendingActions(), 1, true));
        for (String screen : List.of("reviewplan", "activitylog")) {
            assertPlain(screen, fx(() -> DashboardTest.text(tall(screen).root())));
        }
        assertEquals(3, executor().undoRun(result.runId(), 1));
        assertPlain("log setelah dibatalkan", fx(() -> DashboardTest.text(tall("activitylog").root())));
    }

    @Test
    void oldLogEntriesStayReadableAndTheirFilesCanStillBeOpened() throws Exception {
        Path file = Files.writeString(Files.createDirectories(tmp.resolve("out")).resolve("2027-01-04T0900-penawaran-kopi-senja.html"), "<html></html>");
        String[][] rows = {
                {"create_project", "WRITE", "Proyek baru \"Branding\" untuk Kopi Senja, fee Rp2.000.000", "Proyek dibuat (id 5)"},
                {"create_task", "WRITE", "Task \"Sketsa logo\" di Branding, deadline 2027-01-12, 6 jam", "Task dibuat (id 7)"},
                {"reschedule_task", "WRITE", "Geser \"Foto produk\" dari 2027-01-16 ke 2027-01-22 (penuh)", "Deadline task 2 digeser"},
                {"generate_quotation", "EXTERNAL", "Penawaran untuk Kopi Senja (Branding), total Rp2.000.000", "Penawaran disimpan: " + file}};
        for (String[] r : rows) {
            sql("INSERT INTO agent_log (run_id, user_id, tool_name, risk, input_json, summary, status, result, created_at) VALUES ('lama', 1, '"
                    + String.join("', '", r[0], r[1], "{}", r[2], "EXECUTED", r[3], "2027-01-04T09:00:00") + "')");
        }
        fx(() -> {
            Screen s = tall("activitylog");
            String text = DashboardTest.text(s.root());
            assertPlain("log lama", text);
            assertTrue(text.contains("Tugas \"Sketsa logo\" di Branding, deadline 12 Jan 2027, 6 jam"), text);
            assertTrue(text.contains("4 Jan 2027"), text);
            assertEquals(1, s.root().lookupAll(".btn-icon").stream().filter(n -> "Buka file".equals(n.getAccessibleText())).count());
            return null;
        });
    }
}
