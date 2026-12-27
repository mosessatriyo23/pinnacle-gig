package com.rplbo.ukdw.todolistfix.agent;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Menguji loop agen dengan respons Claude palsu (tanpa API key, tanpa biaya),
 * memakai database SQLite sementara.
 */
class AgentOrchestratorTest {

    @TempDir
    Path tmp;
    private String dbUrl;
    private Path outDir;

    @BeforeEach
    void setUp() throws Exception {
        dbUrl = "jdbc:sqlite:" + tmp.resolve("test.sqlite").toString().replace('\\', '/');
        outDir = tmp.resolve("out");
        try (Connection c = conn(); Statement st = c.createStatement()) {
            DatabaseUtil.initializeDatabase(c);
            st.execute("INSERT INTO users (id, username, password) VALUES (1, 'rina', 'x')");
            st.execute("INSERT INTO kategori (id, nama_kategori, user_id, client_name) VALUES (1, 'Batik Larasati', 1, 'Larasati')");
            st.execute("INSERT INTO task (id, judul, kategori_id, idUser, deadline, progress, estimasi_jam) "
                    + "VALUES (1, 'Katalog Batik', 1, 1, '2027-01-15T23:59', 'Belum Selesai', 30)");
            st.execute("INSERT INTO task (id, judul, kategori_id, idUser, deadline, progress, estimasi_jam) "
                    + "VALUES (2, 'Foto produk', 1, 1, '2027-01-16T23:59', 'Belum Selesai', 12)");
        }
    }

    private Connection conn() throws SQLException {
        return DatabaseUtil.open(dbUrl);
    }

    /** Pengirim palsu: mengembalikan respons berurutan dan menyimpan request yang dikirim. */
    static final class ScriptedSender implements AgentOrchestrator.MessageSender {
        final Deque<BetaMessage> replies = new ArrayDeque<>();
        final List<MessageCreateParams> requests = new ArrayList<>();

        ScriptedSender reply(String stopReason, String contentJson) {
            String json = "{\"id\":\"msg_" + replies.size() + "\",\"type\":\"message\",\"role\":\"assistant\","
                    + "\"model\":\"claude-opus-5-5\",\"content\":" + contentJson + ",\"stop_reason\":\"" + stopReason
                    + "\",\"stop_sequence\":null,\"usage\":{\"input_tokens\":10,\"output_tokens\":10}}";
            try {
                replies.add(ObjectMappers.jsonMapper().readValue(json, BetaMessage.class));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return this;
        }

        @Override
        public BetaMessage send(MessageCreateParams params) {
            requests.add(params);
            return replies.removeFirst();
        }
    }

    private static String toolUse(String id, String name, String inputJson) {
        return "{\"type\":\"tool_use\",\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"input\":" + inputJson + "}";
    }

    private static ScriptedSender kopiSenjaScript() {
        return new ScriptedSender()
                .reply("tool_use", "[" + toolUse("t1", "extract_brief",
                        "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding Kopi Senja\",\"scope\":[\"Logo\",\"5 desain feed IG\"],"
                                + "\"fee\":2000000,\"deadline\":\"2027-01-20\",\"revision_quota\":2}")
                        + "," + toolUse("t2", "submit_plan", "{\"steps\":[\"Baca brief\",\"Cek kapasitas\",\"Susun task\"]}") + "]")
                .reply("tool_use", "[" + toolUse("t3", "check_capacity",
                        "{\"start_date\":\"2027-01-11\",\"end_date\":\"2027-01-24\",\"weekly_limit_hours\":40}")
                        + "," + toolUse("t4", "list_tasks", "{}") + "]")
                .reply("tool_use", "["
                        + toolUse("t5", "create_project", "{\"name\":\"Branding Kopi Senja\",\"client_name\":\"Kopi Senja\",\"fee\":2000000,\"revision_quota\":2,\"scope\":[\"Logo\"]}") + ","
                        + toolUse("t6", "create_task", "{\"title\":\"Sketsa logo\",\"project_name\":\"Branding Kopi Senja\",\"deadline\":\"20 Jan\",\"estimated_hours\":6}") + ","
                        + toolUse("t7", "reschedule_task", "{\"task_id\":2,\"new_deadline\":\"2027-01-22\",\"reason\":\"minggu 11-17 Jan overload\"}") + ","
                        + toolUse("t8", "generate_quotation", "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding Kopi Senja\",\"items\":[{\"description\":\"Logo\",\"amount\":1200000},{\"description\":\"5 feed IG\",\"amount\":800000}]}") + ","
                        + toolUse("t9", "delete_task", "{\"task_id\":1}") + "]")
                .reply("tool_use", "[" + toolUse("t10", "create_task",
                        "{\"title\":\"Sketsa logo\",\"project_name\":\"Branding Kopi Senja\",\"deadline\":\"2027-01-12\",\"estimated_hours\":6}") + "]")
                .reply("end_turn", "[{\"type\":\"text\",\"text\":\"Rencana siap: 1 proyek, 1 task, 1 jadwal digeser, 1 penawaran.\"}]");
    }

    private AgentOrchestrator orchestrator(ScriptedSender sender) {
        return new AgentOrchestrator(sender, PinnacleTools.registry(), this::conn, "claude-opus-5-5", outDir);
    }

    private PlanExecutor executor() {
        return new PlanExecutor(this::conn, outDir, PinnacleTools.registry());
    }

    private void sql(String statement) throws SQLException {
        try (Connection c = conn(); Statement st = c.createStatement()) {
            st.execute(statement);
        }
    }

    private int count(String sql) throws SQLException {
        try (Connection c = conn(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : -1;
        }
    }

    @Test
    void agentReadsFreelyButHoldsEveryChange() throws Exception {
        ScriptedSender sender = kopiSenjaScript();
        List<AgentEvent> events = new ArrayList<>();

        AgentRunResult result = orchestrator(sender).run("Mas, mau bikin logo + 5 feed IG...", 1, LocalDate.of(2027, 1, 4), events::add);

        assertEquals(AgentRunResult.Status.COMPLETED, result.status());
        assertEquals(5, result.iterations());
        assertEquals("Rencana siap: 1 proyek, 1 task, 1 jadwal digeser, 1 penawaran.", result.finalText());

        // 4 usulan ditahan: create_project, reschedule_task, generate_quotation, create_task (yang sudah diperbaiki)
        List<String> held = result.pendingActions().stream().map(a -> a.tool().name()).toList();
        assertEquals(List.of("create_project", "reschedule_task", "generate_quotation", "create_task"), held);
        assertTrue(result.pendingActions().get(1).summary().contains("Foto produk"));
        assertTrue(result.pendingActions().get(2).summary().contains("Rp2.000.000"), result.pendingActions().get(2).summary());

        // Deadline salah format dan tool yang tidak ada dikembalikan sebagai error ke agen
        List<String> errors = events.stream().filter(e -> e.type() == AgentEvent.Type.TOOL_ERROR).map(AgentEvent::message).toList();
        assertEquals(2, errors.size(), errors.toString());
        assertTrue(errors.get(0).contains("YYYY-MM-DD"));
        assertTrue(errors.get(1).contains("delete_task"));

        // Kapasitas: minggu 11-17 Jan berisi 42 jam > 40 => overload
        String capacity = events.stream().filter(e -> "check_capacity".equals(e.toolName())).findFirst().orElseThrow().message();
        assertTrue(capacity.contains("\"hours\":42.0") && capacity.contains("\"overload\":true"), capacity);
        assertTrue(events.stream().anyMatch(e -> e.type() == AgentEvent.Type.PLAN));

        // Database belum berubah sama sekali
        assertEquals(2, count("SELECT COUNT(*) FROM task"));
        assertEquals(1, count("SELECT COUNT(*) FROM kategori"));

        // Request: model benar, 10 tool terdaftar, riwayat bertambah tiap iterasi
        assertEquals(5, sender.requests.size());
        assertEquals("claude-opus-5-5", sender.requests.get(0).model().asString());
        assertEquals(10, sender.requests.get(0).tools().orElseThrow().size());
        assertEquals(9, sender.requests.get(4).messages().size());
    }

    @Test
    void approvedPlanRunsInOneTransactionAndExternalNeedsPin() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        PlanExecutor executor = executor();
        result.pendingActions().forEach(PendingAction::approve);

        assertThrows(IllegalStateException.class, () -> executor.execute(result.runId(), result.pendingActions(), 1, false));
        assertEquals(2, count("SELECT COUNT(*) FROM task"));

        assertTrue(executor.execute(result.runId(), result.pendingActions(), 1, true));
        assertTrue(result.pendingActions().stream().allMatch(a -> a.status() == PendingAction.Status.EXECUTED));
        assertEquals(3, count("SELECT COUNT(*) FROM task"));
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE judul = 'Sketsa logo' AND estimasi_jam = 6 "
                + "AND kategori_id = (SELECT id FROM kategori WHERE nama_kategori = 'Branding Kopi Senja')"));
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE id = 2 AND deadline = '2027-01-22T23:59'"));
        assertEquals(4, count("SELECT COUNT(*) FROM agent_log WHERE status = 'EXECUTED'"));
        try (var files = Files.list(outDir)) {
            assertEquals(1, files.filter(p -> p.getFileName().toString().endsWith("penawaran-kopi-senja.html")).count());
        }
    }

    @Test
    void proposalsAreCheckedAgainstDatabaseAndPlan() throws Exception {
        ScriptedSender sender = new ScriptedSender()
                .reply("tool_use", "["
                        + toolUse("a1", "create_task", "{\"title\":\"X\",\"project_name\":\"Tidak Ada\",\"deadline\":\"2027-01-12\",\"estimated_hours\":2}") + ","
                        + toolUse("a2", "create_project", "{\"name\":\"Batik Larasati\",\"client_name\":\"Larasati\"}") + ","
                        + toolUse("a3", "create_project", "{\"name\":\"Baru\",\"client_name\":\"B\"}") + ","
                        + toolUse("a4", "create_project", "{\"name\":\"Baru\",\"client_name\":\"B\"}") + ","
                        + toolUse("a5", "create_task", "{\"title\":\"Y\",\"project_name\":\"Baru\",\"deadline\":\"2027-01-12\",\"estimated_hours\":2}") + ","
                        + toolUse("a6", "reschedule_task", "{\"task_id\":2,\"new_deadline\":\"2027-01-22\",\"reason\":\"r\"}") + ","
                        + toolUse("a7", "reschedule_task", "{\"task_id\":2,\"new_deadline\":\"2027-01-23\",\"reason\":\"r\"}") + ","
                        + toolUse("a8", "reschedule_task", "{\"task_id\":99,\"new_deadline\":\"2027-01-23\",\"reason\":\"r\"}") + "]")
                .reply("end_turn", "[{\"type\":\"text\",\"text\":\"ok\"}]");
        List<AgentEvent> events = new ArrayList<>();

        AgentRunResult result = orchestrator(sender).run("brief", 1, LocalDate.of(2027, 1, 4), events::add);

        // Yang diterima: proyek "Baru" (sekali), task di proyek "Baru", satu reschedule task 2
        assertEquals(List.of("create_project", "create_task", "reschedule_task"),
                result.pendingActions().stream().map(a -> a.tool().name()).toList());
        List<String> errors = events.stream().filter(e -> e.type() == AgentEvent.Type.TOOL_ERROR).map(AgentEvent::message).toList();
        assertEquals(5, errors.size(), errors.toString());
        assertTrue(errors.get(0).contains("'Tidak Ada' tidak ada"));
        assertTrue(errors.get(1).contains("sudah ada"));
        assertTrue(errors.get(2).contains("sudah diusulkan di rencana ini"));
        assertTrue(errors.get(3).contains("sudah diusulkan untuk digeser"));
        assertTrue(errors.get(4).contains("tidak ditemukan"));
    }

    @Test
    void rejectingAProjectBlocksTasksThatNeedItBeforeAnythingRuns() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        List<PendingAction> actions = result.pendingActions();
        actions.get(0).reject();                  // tolak create_project...
        actions.get(1).approve();                 // ...setujui reschedule
        actions.get(3).approve();                 // ...dan create_task yang butuh proyek itu

        PlanValidationException e = assertThrows(PlanValidationException.class,
                () -> executor().execute(result.runId(), actions, 1, false));
        assertEquals(1, e.problems().size());
        assertTrue(e.problems().get(0).startsWith("#4 create_task"), e.problems().toString());
        // Tidak ada yang dijalankan, reschedule juga tidak
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE id = 2 AND deadline = '2027-01-16T23:59'"));
        assertEquals(0, count("SELECT COUNT(*) FROM agent_log"));
    }

    @Test
    void editedInputIsRevalidatedAndSummaryUpdated() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        List<PendingAction> actions = result.pendingActions();
        actions.forEach(PendingAction::approve);
        PendingAction task = actions.get(3);

        task.input().put("deadline", "besok");
        List<String> problems = executor().validate(actions, 1);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).contains("YYYY-MM-DD"));

        task.input().put("deadline", "2027-01-13");
        task.input().put("estimated_hours", 8);
        assertTrue(executor().validate(actions, 1).isEmpty());
        assertTrue(task.summary().contains("2027-01-13") && task.summary().contains("8 jam"), task.summary());
    }

    @Test
    void oneFailedWriteRollsBackTheWholePlan() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        List<PendingAction> actions = result.pendingActions();
        actions.forEach(PendingAction::approve);
        // Simulasi kegagalan di tengah transaksi: insert task ditolak database
        sql("CREATE TRIGGER gagal BEFORE INSERT ON task BEGIN SELECT RAISE(ABORT, 'disk penuh'); END");

        assertFalse(executor().execute(result.runId(), actions, 1, true));
        assertTrue(actions.stream().allMatch(a -> a.status() == PendingAction.Status.FAILED));
        assertEquals(1, count("SELECT COUNT(*) FROM kategori"));                       // proyek ikut batal
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE id = 2 AND deadline = '2027-01-16T23:59'"));
        assertTrue(!Files.exists(outDir) || isEmpty(outDir));                         // penawaran tidak dibuat
    }

    private static boolean isEmpty(Path dir) throws Exception {
        try (var f = Files.list(dir)) {
            return f.findAny().isEmpty();
        }
    }

    @Test
    void undoRunRestoresDatabaseInReverseOrder() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        result.pendingActions().forEach(PendingAction::approve);
        PlanExecutor executor = executor();
        assertTrue(executor.execute(result.runId(), result.pendingActions(), 1, true));
        assertEquals(3, count("SELECT COUNT(*) FROM task"));

        // 3 aksi WRITE dibatalkan; penawaran (EXTERNAL) tidak punya undo
        assertEquals(3, executor.undoRun(result.runId(), 1));
        assertEquals(2, count("SELECT COUNT(*) FROM task"));
        assertEquals(1, count("SELECT COUNT(*) FROM kategori"));
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE id = 2 AND deadline = '2027-01-16T23:59'"));
        assertEquals(3, count("SELECT COUNT(*) FROM agent_log WHERE status = 'UNDONE'"));
        assertThrows(IllegalStateException.class, () -> executor.undoRun(result.runId(), 1));
    }

    @Test
    void undoRefusesWhenDataChangedAfterwards() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        result.pendingActions().get(1).approve();  // hanya reschedule task 2
        PlanExecutor executor = executor();
        assertTrue(executor.execute(result.runId(), result.pendingActions(), 1, false));
        sql("UPDATE task SET deadline = '2027-01-30T23:59' WHERE id = 2");   // pengguna mengubah lagi

        int logId = count("SELECT id FROM agent_log WHERE tool_name = 'reschedule_task'");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> executor.undoAction(logId, 1));
        assertTrue(e.getMessage().contains("sudah diubah lagi"));
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE id = 2 AND deadline = '2027-01-30T23:59'"));
    }

    @Test
    void refusalStopsTheRunWithoutChanges() throws Exception {
        ScriptedSender sender = new ScriptedSender().reply("refusal", "[]");
        AgentRunResult result = orchestrator(sender).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        assertEquals(AgentRunResult.Status.FAILED, result.status());
        assertFalse(result.hasPendingActions());
    }

    @Test
    void loopStopsAtIterationLimit() throws Exception {
        ScriptedSender sender = new ScriptedSender();
        for (int i = 0; i < AgentOrchestrator.MAX_ITERATIONS; i++) {
            sender.reply("tool_use", "[" + toolUse("l" + i, "list_projects", "{}") + "]");
        }
        AgentRunResult result = orchestrator(sender).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        assertEquals(AgentRunResult.Status.PARTIAL, result.status());
        assertEquals(AgentOrchestrator.MAX_ITERATIONS, result.iterations());
    }

    // ---- 1.2 penawaran

    private static final String QUOTE = "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding\",\"items\":[%s]}";

    private AgentRunResult propose(String tool, String... inputs) {
        StringBuilder uses = new StringBuilder("[");
        for (int i = 0; i < inputs.length; i++) uses.append(i > 0 ? "," : "").append(toolUse("p" + i, tool, inputs[i]));
        ScriptedSender sender = new ScriptedSender().reply("tool_use", uses + "]")
                .reply("end_turn", "[{\"type\":\"text\",\"text\":\"ok\"}]");
        return orchestrator(sender).run("brief", 1, LocalDate.of(2027, 1, 4), errors::add);
    }

    private final List<AgentEvent> errors = new ArrayList<>();

    @Test
    void quotationItemsNeedAPositiveAmountAndADescription() {
        AgentRunResult result = propose("generate_quotation",
                QUOTE.formatted("{\"description\":\"Logo\",\"amount\":-500000}"),
                QUOTE.formatted("{\"description\":\"Logo\",\"amount\":1000000},{\"description\":\"Diskon\",\"amount\":0}"),
                QUOTE.formatted("{\"description\":\" \",\"amount\":1000000}"),
                QUOTE.formatted("{\"description\":\"Logo\",\"amount\":1000000}"));
        assertEquals(1, result.pendingActions().size(), result.pendingActions().toString());
        List<String> messages = errors.stream().filter(e -> e.type() == AgentEvent.Type.TOOL_ERROR).map(AgentEvent::message).toList();
        assertEquals(3, messages.size());
        assertTrue(messages.get(0).contains("Logo") && messages.get(0).contains("lebih dari 0"), messages.get(0));
        assertTrue(messages.get(1).contains("Diskon"), messages.get(1));
    }

    @Test
    void twoQuotationsForOneClientNeverOverwriteEachOther() throws Exception {
        AgentRunResult result = propose("generate_quotation",
                QUOTE.formatted("{\"description\":\"Paket A\",\"amount\":1000000}"),
                QUOTE.formatted("{\"description\":\"Paket B\",\"amount\":2000000}"));
        result.pendingActions().forEach(PendingAction::approve);
        assertTrue(executor().execute(result.runId(), result.pendingActions(), 1, true));

        try (var files = Files.list(outDir)) {
            List<Path> all = files.toList();
            assertEquals(2, all.size(), all.toString());
            String together = Files.readString(all.get(0)) + Files.readString(all.get(1));
            assertTrue(together.contains("Paket A") && together.contains("Paket B"));
            assertTrue(all.stream().allMatch(p -> p.toString().endsWith(".html")));
        }
    }

    // ---- 1.3 log agen

    private void breakAuditLog(String when) throws SQLException {
        sql("CREATE TRIGGER log_rusak BEFORE INSERT ON agent_log " + when + " BEGIN SELECT RAISE(ABORT, 'log rusak'); END");
    }

    @Test
    void changesAreRolledBackWhenTheAuditLogCannotBeWritten() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        result.pendingActions().forEach(PendingAction::approve);
        breakAuditLog("");

        assertFalse(executor().execute(result.runId(), result.pendingActions(), 1, true));

        assertTrue(result.pendingActions().stream().allMatch(a -> a.status() == PendingAction.Status.FAILED));
        assertEquals(2, count("SELECT COUNT(*) FROM task"));
        assertEquals(1, count("SELECT COUNT(*) FROM kategori"));
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE id = 2 AND deadline = '2027-01-16T23:59'"));
        assertTrue(!Files.exists(outDir) || isEmpty(outDir), "penawaran tidak dibuat");
        String message = result.pendingActions().get(0).result();
        assertTrue(message.contains("Log aktivitas") && message.contains("tidak ada perubahan"), message);
    }

    @Test
    void failedExternalLogKeepsTheLogAndUndoOfSavedChanges() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        result.pendingActions().forEach(PendingAction::approve);
        breakAuditLog("WHEN NEW.risk = 'EXTERNAL'");

        executor().execute(result.runId(), result.pendingActions(), 1, true);

        assertEquals(3, count("SELECT COUNT(*) FROM agent_log WHERE status = 'EXECUTED' AND undo_json IS NOT NULL"));
        PendingAction quote = result.pendingActions().get(2);
        assertEquals(PendingAction.Status.EXECUTED, quote.status(), "file tetap dibuat");
        assertTrue(quote.result().contains("tidak tercatat"), quote.result());
        assertEquals(3, executor().undoRun(result.runId(), 1));
    }

    @Test
    void failedPlanIsRecordedAsFailed() throws Exception {
        AgentRunResult result = orchestrator(kopiSenjaScript()).run("brief", 1, LocalDate.of(2027, 1, 4), null);
        result.pendingActions().forEach(PendingAction::approve);
        sql("CREATE TRIGGER gagal BEFORE INSERT ON task BEGIN SELECT RAISE(ABORT, 'disk penuh'); END");
        assertFalse(executor().execute(result.runId(), result.pendingActions(), 1, true));
        assertEquals(4, count("SELECT COUNT(*) FROM agent_log WHERE status = 'FAILED'"));
        assertEquals(4, count("SELECT COUNT(*) FROM agent_log"));
    }

    // ---- 1.4 undo

    private String executedTask() throws Exception {
        AgentRunResult result = propose("create_task",
                "{\"title\":\"Sketsa logo\",\"project_name\":\"Batik Larasati\",\"deadline\":\"2027-01-12\",\"estimated_hours\":6}");
        result.pendingActions().forEach(PendingAction::approve);
        assertTrue(executor().execute(result.runId(), result.pendingActions(), 1, false));
        return result.runId();
    }

    @Test
    void undoKeepsATaskTheUserHasChanged() throws Exception {
        for (String change : List.of("deskripsi = 'Klien minta warna hijau'", "progress = 'Selesai'", "prioritas = 1",
                "estimasi_jam = 9", "kategori_id = NULL", "judul = 'Sketsa logo v2'", "deadline = '2027-01-14T00:00'")) {
            String run = executedTask();
            int id = count("SELECT MAX(id) FROM task");
            sql("UPDATE task SET " + change + " WHERE id = " + id);
            IllegalStateException e = assertThrows(IllegalStateException.class, () -> executor().undoRun(run, 1), change);
            assertTrue(e.getMessage().contains("sudah diubah"), e.getMessage());
            assertEquals(1, count("SELECT COUNT(*) FROM task WHERE id = " + id), change);
        }
    }

    @Test
    void undoStillRemovesAnUntouchedTask() throws Exception {
        String run = executedTask();
        assertEquals(1, executor().undoRun(run, 1));
        assertEquals(2, count("SELECT COUNT(*) FROM task"));
    }

    @Test
    void undoDataFromOlderVersionsStillWorks() throws Exception {
        String run = executedTask();
        int id = count("SELECT MAX(id) FROM task");
        sql("UPDATE agent_log SET undo_json = '{\"task_id\":" + id + "}'");
        assertEquals(1, executor().undoRun(run, 1));
        assertEquals(2, count("SELECT COUNT(*) FROM task"));
    }

    @Test
    void undoKeepsAProjectTheUserHasChanged() throws Exception {
        AgentRunResult result = propose("create_project", "{\"name\":\"Branding\",\"client_name\":\"Kopi Senja\",\"fee\":2000000}");
        result.pendingActions().forEach(PendingAction::approve);
        assertTrue(executor().execute(result.runId(), result.pendingActions(), 1, false));
        sql("UPDATE kategori SET fee = 2500000 WHERE nama_kategori = 'Branding'");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> executor().undoRun(result.runId(), 1));
        assertTrue(e.getMessage().contains("sudah diubah"), e.getMessage());
        assertEquals(1, count("SELECT COUNT(*) FROM kategori WHERE nama_kategori = 'Branding'"));

        sql("UPDATE kategori SET fee = 2000000 WHERE nama_kategori = 'Branding'");
        assertEquals(1, executor().undoRun(result.runId(), 1));
        assertEquals(0, count("SELECT COUNT(*) FROM kategori WHERE nama_kategori = 'Branding'"));
    }

    // ---- 1.5 menghentikan agen

    @Test
    void cancelledRunMakesNoFurtherRequests() {
        ScriptedSender script = kopiSenjaScript();
        AtomicBoolean cancelled = new AtomicBoolean();
        List<AgentEvent> events = new ArrayList<>();
        AgentOrchestrator agent = new AgentOrchestrator(params -> {
            BetaMessage reply = script.send(params);
            if (script.requests.size() == 2) cancelled.set(true);   // dihentikan saat permintaan kedua masih berjalan
            return reply;
        }, PinnacleTools.registry(), this::conn, "claude-opus-5-5", outDir);

        AgentRunResult result = agent.run("brief", 1, LocalDate.of(2027, 1, 4), events::add, cancelled::get);

        assertEquals(2, script.requests.size());
        assertEquals(AgentRunResult.Status.CANCELLED, result.status());
        assertFalse(result.hasPendingActions());
        assertEquals(AgentEvent.Type.CANCELLED, events.get(events.size() - 1).type());
        assertTrue(events.stream().noneMatch(e -> e.type() == AgentEvent.Type.ERROR));
    }

    @Test
    void runCancelledBeforeItStartsMakesNoRequest() {
        ScriptedSender script = kopiSenjaScript();
        AgentRunResult result = orchestrator(script).run("brief", 1, LocalDate.of(2027, 1, 4), null, () -> true);
        assertEquals(0, script.requests.size());
        assertEquals(AgentRunResult.Status.CANCELLED, result.status());
    }

    @Test
    void unwritableOutputFolderIsExplained() throws Exception {
        AgentRunResult result = propose("generate_quotation", "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding\","
                + "\"items\":[{\"description\":\"Logo\",\"amount\":1200000}]}");
        result.pendingActions().forEach(PendingAction::approve);
        Path notAFolder = Files.writeString(outDir.resolveSibling("terpakai"), "");
        assertFalse(new PlanExecutor(this::conn, notAFolder, PinnacleTools.registry())
                .execute(result.runId(), result.pendingActions(), 1, true));
        String reason = result.pendingActions().get(0).result();
        assertTrue(reason.startsWith("Dokumen tidak bisa disimpan di " + notAFolder), reason);
    }
}
