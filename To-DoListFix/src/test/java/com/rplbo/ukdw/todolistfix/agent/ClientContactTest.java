package com.rplbo.ukdw.todolistfix.agent;

import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Kontak yang diketik di pesan untuk klien ikut tersimpan di proyeknya, tetapi tidak pernah di proyek yang salah. */
class ClientContactTest {

    private static final String PHONE = "0812-3456-7890";

    @TempDir
    Path tmp;
    private PlanExecutor executor;

    @BeforeEach
    void setUp() throws Exception {
        useTemporaryDatabase(tmp);
        executor = new PlanExecutor(DatabaseUtil::getConnection, tmp.resolve("out"), PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4));
    }

    @AfterEach
    void tearDown() { SessionHelper.setCurrentUser(-1); }

    private static PendingAction action(int seq, String tool, Map<String, Object> input) {
        PendingAction a = new PendingAction(seq, PinnacleTools.registry().get(tool).orElseThrow(), input, "");
        a.approve();
        return a;
    }

    private static PendingAction project(int seq, String name, String client) {
        return action(seq, "create_project", Map.of("name", name, "client_name", client));
    }

    private static PendingAction task(int seq, String project) {
        return action(seq, "create_task", Map.of("title", "Logo", "deadline", "2027-01-08", "estimated_hours", 4, "project_name", project));
    }

    /** Hanya WhatsApp yang diisi, jadi pesannya menjadi draf dan tidak butuh Gmail. */
    private static PendingAction message(int seq, String recipient, String phone) {
        return action(seq, "draft_client_email", new LinkedHashMap<>(Map.of("to_name", recipient, "subject", "Halo", "body", "Isi", "to_whatsapp", phone)));
    }

    private static void saved(int id, String name, String client, String email, String phone) throws Exception {
        sql("INSERT INTO kategori (id, nama_kategori, user_id, client_name, client_email, client_whatsapp) VALUES (" + id + ", '" + name + "', 1, '"
                + client + "', " + (email == null ? "NULL" : "'" + email + "'") + ", " + (phone == null ? "NULL" : "'" + phone + "'") + ")");
    }

    private static String contact(String project) throws Exception {
        try (var c = DatabaseUtil.getConnection(); var st = c.createStatement();
             var rs = st.executeQuery("SELECT client_email, client_whatsapp FROM kategori WHERE nama_kategori = '" + project + "'")) {
            return rs.next() ? rs.getString(1) + " / " + rs.getString(2) : "tidak ada";
        }
    }

    private boolean run(PendingAction... plan) throws Exception { return executor.execute("r1", List.of(plan), 1, true); }

    private static int logged() throws Exception { return count("SELECT COUNT(*) FROM agent_log WHERE tool_name = 'save_client_contact'"); }

    @Test
    void aNewProjectGetsTheContactAndCanStillBeUndone() throws Exception {
        PendingAction message = message(3, "Bu Wati", PHONE);
        List<PendingAction> plan = List.of(project(1, "Rebranding", "Roti Pagi (Bu Wati)"), task(2, "rebranding"), message);
        assertEquals("Rebranding", executor.contactProject(plan, message, 1));
        assertEquals(0, count("SELECT COUNT(*) FROM kategori"), "memeriksa rencana tidak menyimpan apa pun");

        assertTrue(executor.execute("r1", plan, 1, true));
        assertEquals("null / " + PHONE, contact("Rebranding"));
        assertEquals(1, count("SELECT COUNT(*) FROM agent_log WHERE tool_name = 'save_client_contact' AND risk = 'WRITE' AND status = 'EXECUTED' "
                + "AND summary = 'WhatsApp klien di proyek \"Rebranding\"' AND undo_json IS NOT NULL"));

        assertEquals(3, executor.undoRun("r1", 1));
        assertEquals("tidak ada", contact("Rebranding"));
    }

    @Test
    void onlyEmptyContactsAreFilled() throws Exception {
        saved(1, "Branding", "Kopi Senja", "lama@contoh.com", null);
        PendingAction message = message(2, "Mas Dimas", PHONE);
        message.input().put("to_email", "baru@contoh.com"); // hanya untuk pratinjau; tanpa Gmail tidak bisa dijalankan
        assertEquals("Branding", executor.contactProject(List.of(task(1, "Branding"), message), message, 1));
        message.input().remove("to_email");
        assertTrue(run(task(1, "Branding"), message));
        assertEquals("lama@contoh.com / " + PHONE, contact("Branding"));

        PendingAction again = message(2, "Mas Dimas", "0899-9999-9999");
        assertNull(executor.contactProject(List.of(task(1, "Branding"), again), again, 1));
        assertTrue(run(task(1, "Branding"), again));
        assertEquals("lama@contoh.com / " + PHONE, contact("Branding"));
        assertEquals(1, logged(), "tidak ada yang berubah, jadi tidak dicatat");
    }

    @Test
    void twoMessagesToOneClientAreSavedOnce() throws Exception {
        assertTrue(run(project(1, "Rebranding", "Bu Wati"), message(2, "Bu Wati", PHONE), message(3, "bu wati", "0899-9999-9999")));
        assertEquals("null / " + PHONE, contact("Rebranding"));
        assertEquals(1, logged());
    }

    @Test
    void anUncertainProjectStaysEmpty() throws Exception {
        // Dua penerima untuk satu proyek: salah satunya bukan kliennya.
        assertTrue(run(project(1, "Rebranding", "Roti Pagi (Bu Wati)"), message(2, "Pak Budi Percetakan", PHONE), message(3, "Bu Wati", "0899-9999-9999")));
        assertEquals("null / null", contact("Rebranding"));
        // Tidak ada proyek di rencana, dan dua proyek punya klien dengan nama yang sama.
        saved(11, "Logo", "Rina", null, null);
        saved(12, "Menu", "Rina", null, null);
        assertTrue(run(message(1, "Rina", PHONE)));
        assertEquals("null / null", contact("Logo"));
        assertEquals("null / null", contact("Menu"));
        assertEquals(0, logged());
    }

    @Test
    void theClientNameDecidesWhenThePlanDoesNot() throws Exception {
        saved(1, "Logo", "Rina", null, null);
        saved(2, "Menu", "Bu Wati", null, null);
        sql("INSERT INTO users (id, username, password) VALUES (2, 'budi', 'x')");
        sql("INSERT INTO kategori (id, nama_kategori, user_id, client_name) VALUES (3, 'Milik Budi', 2, 'Rina')");
        assertTrue(run(message(1, "rina", PHONE)));
        assertEquals("null / " + PHONE, contact("Logo"));
        assertEquals("null / null", contact("Menu"));
        assertEquals("null / null", contact("Milik Budi"));
        assertTrue(run(task(1, "Logo"), task(2, "Menu"), message(3, "Bu Wati", "0899-9999-9999")));
        assertEquals("null / 0899-9999-9999", contact("Menu"));
    }

    @Test
    void undoKeepsAContactTheUserChangedLater() throws Exception {
        saved(1, "Logo", "Rina", null, null);
        assertTrue(run(message(1, "Rina", PHONE)));
        sql("UPDATE kategori SET client_whatsapp = '0811-1111-1111', client_email = 'rina@contoh.com' WHERE id = 1");
        assertEquals(1, executor.undoRun("r1", 1));
        assertEquals("rina@contoh.com / 0811-1111-1111", contact("Logo"));
    }

    @Test
    void nothingIsSavedForRejectedMessagesOrFailedPlans() throws Exception {
        saved(1, "Logo", "Rina", null, null);
        PendingAction rejected = message(1, "Rina", PHONE);
        rejected.reject();
        assertNull(executor.contactProject(List.of(rejected), rejected, 1));
        assertTrue(run(rejected));
        sql("CREATE TRIGGER tolak BEFORE INSERT ON agent_log WHEN NEW.tool_name = 'save_client_contact' BEGIN SELECT RAISE(ABORT, 'uji'); END");
        PendingAction message = message(2, "Rina", PHONE);
        assertFalse(run(task(1, "Logo"), message));
        assertEquals("null / null", contact("Logo"));
        assertEquals(0, count("SELECT COUNT(*) FROM task"), "tugasnya ikut dibatalkan");
        assertEquals(PendingAction.Status.FAILED, message.status());
    }

    @Test
    void theAgentDoesNotKnowThisStep() { assertTrue(PinnacleTools.registry().get("save_client_contact").isEmpty()); }
}
