package com.rplbo.ukdw.todolistfix.agent;

import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.rplbo.ukdw.todolistfix.agent.ScriptedSender.toolUse;
import static org.junit.jupiter.api.Assertions.*;

/** Isian yang tidak masuk akal ditolak, baik diusulkan agen maupun diketik pengguna di Tinjau Rencana. */
class PlanLimitsTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 4);

    @TempDir
    Path tmp;

    @BeforeEach
    void setUp() throws Exception {
        try (Connection c = conn(); Statement st = c.createStatement()) {
            DatabaseUtil.initializeDatabase(c);
            st.execute("INSERT INTO users (id, username, password) VALUES (1, 'rina', 'x'), (2, 'budi', 'x')");
            st.execute("INSERT INTO quotation_profile (user_id, name, contact, payment_terms, valid_days) VALUES (1, 'Rina', 'rina@example.com', 'Lunas', 14)");
            st.execute("INSERT INTO kategori (id, nama_kategori, user_id, client_name) VALUES (1, 'Website Batik Lestari', 1, 'Lestari'), (2, 'Milik Budi', 2, 'X')");
            st.execute("INSERT INTO task (id, judul, idUser, deadline, progress, estimasi_jam) VALUES (1, 'Wireframe', 1, '2026-12-20T17:00', 'Belum Selesai', 5), "
                    + "(2, 'Moodboard', 1, '2026-12-28T17:00', 'Selesai', 5)");
        }
    }

    private Connection conn() throws SQLException {
        return DatabaseUtil.open("jdbc:sqlite:" + tmp.resolve("batas.sqlite").toString().replace('\\', '/'));
    }

    private int count(String sql) throws SQLException {
        try (Connection c = conn(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : -1;
        }
    }

    private PlanExecutor executor() { return new PlanExecutor(this::conn, tmp.resolve("out"), PinnacleTools.registry(), () -> TODAY); }

    private static PendingAction reviewed(int seq, String tool, Map<String, Object> input) {
        PendingAction action = new PendingAction(seq, PinnacleTools.registry().get(tool).orElseThrow(), input, "ringkasan");
        action.approve();
        return action;
    }

    /** Usulan agen ini ditolak dengan alasan yang bisa ia perbaiki, dan isian pengguna yang sama tidak bisa dijalankan. */
    private void assertRefused(String tool, String json, String agentText, String userText) throws Exception {
        List<AgentEvent> events = new ArrayList<>();
        ScriptedSender claude = new ScriptedSender().reply("tool_use", "[" + toolUse("t", tool, json) + "]")
                .reply("end_turn", "[{\"type\":\"text\",\"text\":\"Selesai.\"}]");
        AgentRunResult run = new AgentOrchestrator(claude, PinnacleTools.registry(), this::conn, "uji", tmp).run("brief", 1, TODAY, events::add);
        assertEquals(List.of(), run.pendingActions(), json);
        String answer = String.valueOf(claude.requests.get(1)._body());
        assertTrue(answer.contains(agentText), answer.substring(Math.max(0, answer.length() - 600)));

        @SuppressWarnings("unchecked")
        Map<String, Object> input = com.anthropic.core.ObjectMappers.jsonMapper().readValue(json, Map.class);
        List<PendingAction> plan = List.of(reviewed(1, tool, input));
        List<String> problems = executor().validate(plan, 1);
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).endsWith(": " + userText), problems.get(0));
        assertThrows(PlanValidationException.class, () -> executor().execute("r", plan, 1, true));
        assertEquals(0, count("SELECT COUNT(*) FROM agent_log"), "tidak ada yang dijalankan");
    }

    private void assertAccepted(String tool, Map<String, Object> input) throws Exception {
        assertEquals(List.of(), executor().validate(List.of(reviewed(1, tool, input)), 1), input.toString());
    }

    @Test
    void feeAndRevisionQuotaCannotBeNegative() throws Exception {
        assertRefused("create_project", "{\"name\":\"Logo\",\"client_name\":\"Mawar\",\"fee\":-500000}", "'fee' tidak boleh negatif", "Fee tidak boleh kurang dari 0.");
        assertRefused("create_project", "{\"name\":\"Logo\",\"client_name\":\"Mawar\",\"revision_quota\":-2}", "'revision_quota' tidak boleh negatif",
                "Kuota revisi tidak boleh kurang dari 0.");
        assertAccepted("create_project", Map.of("name", "Logo", "client_name", "Mawar", "fee", 0, "revision_quota", 0));
        assertAccepted("create_project", Map.of("name", "Logo", "client_name", "Mawar"));
    }

    @Test
    void deadlinesCannotBeInThePast() throws Exception {
        String agent = "Deadline 2027-01-03 sudah lewat; hari ini 2027-01-04", user = "Deadline 3 Jan 2027 sudah lewat. Pilih hari ini atau setelahnya.";
        assertRefused("create_task", "{\"title\":\"Sketsa\",\"deadline\":\"2027-01-03\",\"estimated_hours\":3}", agent, user);
        assertRefused("reschedule_task", "{\"task_id\":1,\"new_deadline\":\"2027-01-03T23:00\",\"reason\":\"penuh\"}", agent, user);
        assertAccepted("create_task", Map.of("title", "Sketsa", "deadline", "2027-01-04", "estimated_hours", 3));
        assertAccepted("reschedule_task", Map.of("task_id", 1, "new_deadline", "2027-01-04T08:00", "reason", "Tugas yang terlambat tetap bisa digeser"));
    }

    @Test
    void finishedTasksAreNotRescheduled() throws Exception {
        assertRefused("reschedule_task", "{\"task_id\":2,\"new_deadline\":\"2027-02-01\",\"reason\":\"penuh\"}", "Task 2 sudah selesai",
                "Tugas \"Moodboard\" sudah selesai, jadi tidak perlu digeser. Hapus centang usulan ini.");
    }

    /** Tugas yang digeser agen lalu diselesaikan pengguna tetap bisa dibatalkan pergeserannya. */
    @Test
    void aRescheduleCanBeUndoneAfterTheTaskIsFinished() throws Exception {
        assertTrue(executor().execute("r", List.of(reviewed(1, "reschedule_task", Map.of("task_id", 1, "new_deadline", "2027-01-09", "reason", "penuh"))), 1, false));
        try (Connection c = conn(); Statement st = c.createStatement()) { st.execute("UPDATE task SET progress = 'Selesai' WHERE id = 1"); }
        assertEquals(1, executor().undoRun("r", 1));
        assertEquals(1, count("SELECT COUNT(*) FROM task WHERE id = 1 AND deadline = '2026-12-20T17:00'"));
    }

    @Test
    void quotationsCannotAlreadyBeExpired() throws Exception {
        assertRefused("generate_quotation", "{\"client_name\":\"Mawar\",\"project_name\":\"Logo\",\"items\":[{\"description\":\"Logo\",\"amount\":500000}],\"valid_until\":\"2027-01-03\"}",
                "'valid_until' 2027-01-03 sudah lewat", "Masa berlaku penawaran (3 Jan 2027) sudah lewat. Pilih hari ini atau setelahnya, atau kosongkan.");
        List<Map<String, Object>> items = List.of(Map.of("description", "Logo", "amount", 500000));
        assertAccepted("generate_quotation", Map.of("client_name", "Mawar", "project_name", "Logo", "items", items, "valid_until", "2027-01-04"));
        assertAccepted("generate_quotation", Map.of("client_name", "Mawar", "project_name", "Logo", "items", items));
    }

    @Test
    void projectNamesAreComparedLikeAPersonWould() throws Exception {
        assertRefused("create_project", "{\"name\":\"website  BATIK lestari\",\"client_name\":\"Lestari\"}", "Proyek 'Website Batik Lestari' sudah ada",
                "Proyek \"Website Batik Lestari\" sudah ada. Ganti namanya, atau hapus centang usulan ini.");
        assertAccepted("create_project", Map.of("name", "Milik Budi", "client_name", "Proyek pengguna lain tidak ikut dihitung"));

        List<PendingAction> twice = List.of(reviewed(1, "create_project", Map.of("name", "Logo Mawar", "client_name", "Mawar")),
                reviewed(2, "create_project", Map.of("name", "LOGO mawar", "client_name", "Mawar")));
        assertEquals(List.of("#2 Buat proyek baru: Proyek \"Logo Mawar\" sudah diusulkan di atas. Hapus centang salah satunya."), executor().validate(twice, 1));
    }

    /** Beda huruf besar juga tidak boleh membuat tugasnya kehilangan proyek. */
    @Test
    void tasksFindTheirProjectWhenOnlyTheCaseDiffers() throws Exception {
        List<PendingAction> plan = List.of(reviewed(1, "create_project", Map.of("name", "Logo Mawar", "client_name", "Mawar")),
                reviewed(2, "create_task", Map.of("title", "Sketsa", "deadline", "2027-01-08", "estimated_hours", 3, "project_name", "logo mawar")),
                reviewed(3, "create_task", Map.of("title", "Banner", "deadline", "2027-01-08", "estimated_hours", 3, "project_name", "website batik lestari")));
        assertTrue(executor().execute("r", plan, 1, false));
        assertTrue(plan.get(1).summary().contains("di Logo Mawar"), plan.get(1).summary());
        assertEquals(2, count("SELECT COUNT(*) FROM task t JOIN kategori k ON k.id = t.kategori_id WHERE (t.judul = 'Sketsa' AND k.nama_kategori = 'Logo Mawar') "
                + "OR (t.judul = 'Banner' AND k.id = 1)"));
    }

    /** Dua proyek lama yang hanya beda huruf besar tetap bisa dituju dengan nama persisnya. */
    @Test
    void anExactNameWinsOverASimilarOne() throws Exception {
        try (Connection c = conn(); Statement st = c.createStatement()) {
            st.execute("INSERT INTO kategori (id, nama_kategori, user_id) VALUES (3, 'website batik lestari', 1)");
        }
        assertTrue(executor().execute("r", List.of(reviewed(1, "create_task", Map.of("title", "Banner", "deadline", "2027-01-08", "estimated_hours", 3,
                "project_name", "website batik lestari"))), 1, false));
        assertEquals(3, count("SELECT kategori_id FROM task WHERE judul = 'Banner'"));
    }
}
