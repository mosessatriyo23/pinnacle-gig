package com.rplbo.ukdw.todolistfix.agent;

import com.rplbo.ukdw.todolistfix.FakeGoogle;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Email hanya terkirim setelah disetujui dengan PIN, ke alamat yang diisi pengguna, dengan isi yang terakhir dilihatnya. */
class SendEmailTest {

    private static final String SEND = "/gmail/v1/users/me/messages/send";

    @TempDir
    Path tmp;
    private FakeGoogle google;
    private PlanExecutor executor;

    @BeforeEach
    void setUp() throws Exception {
        useTemporaryDatabase(tmp);
        fillQuotationProfile();
        google = new FakeGoogle();
        new GmailAccount("rina@gmail.com", "klien-uji", "kunci-uji", "izin-uji").save(1);
        executor = new PlanExecutor(DatabaseUtil::getConnection, tmp.resolve("out"), PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4));
    }

    @AfterEach
    void tearDown() throws Exception {
        SessionHelper.setCurrentUser(-1);
        google.close();
    }

    private static PendingAction action(int seq, String tool, Map<String, Object> input) {
        PendingAction a = new PendingAction(seq, PinnacleTools.registry().get(tool).orElseThrow(), input, "");
        a.approve();
        return a;
    }

    /** Usulan asli dari agen: tanpa alamat, karena agen tidak bisa mengisinya. */
    private static PendingAction email(int seq) {
        return action(seq, "draft_client_email", Map.of("to_name", "Mbak Rina", "subject", "Penawaran", "body", "Teks asli dari agen"));
    }

    private static PendingAction task(String project) {
        Map<String, Object> input = new LinkedHashMap<>(Map.of("title", "Sketsa logo", "deadline", "2027-02-01", "estimated_hours", 4));
        if (project != null) input.put("project_name", project);
        return action(1, "create_task", input);
    }

    private static PendingAction quotation(int seq) {
        return action(seq, "generate_quotation", Map.of("client_name", "Kopi Senja", "project_name", "Branding",
                "items", List.of(Map.of("description", "Logo", "amount", 2_000_000))));
    }

    private boolean run(PendingAction... plan) throws Exception { return executor.execute("r1", List.of(plan), 1, true); }

    private List<Path> files() throws Exception {
        if (!Files.exists(tmp.resolve("out"))) return List.of();
        try (Stream<Path> files = Files.list(tmp.resolve("out"))) { return files.toList(); }
    }

    @Test
    void theEditedTextIsWhatTheClientReceives() throws Exception {
        PendingAction email = email(1);
        email.input().putAll(Map.of("to_email", "klien@contoh.com", "subject", "Penawaran final", "body", "Teks yang sudah saya edit"));
        assertEquals(List.of(), executor.validate(List.of(email), 1));
        assertEquals(0, google.emails().size(), "memeriksa rencana tidak mengirim apa pun");
        assertThrows(IllegalStateException.class, () -> executor.execute("r1", List.of(email), 1, false), "tanpa PIN");
        assertEquals(0, google.emails().size(), "tanpa PIN tidak ada yang terkirim");

        assertTrue(run(email));
        assertEquals(1, google.emails().size());
        String sent = google.emails().get(0);
        assertTrue(sent.contains("\r\nTo: klien@contoh.com\r\n"), sent);
        assertEquals("Penawaran final", FakeGoogle.subject(sent));
        assertEquals("Teks yang sudah saya edit", FakeGoogle.body(sent));
        assertTrue(email.result().startsWith("Email terkirim ke klien@contoh.com dari rina@gmail.com. Salinannya: "), email.result());
        assertTrue(Files.readString(files().get(0)).contains("Teks yang sudah saya edit"));
        assertEquals(1, count("SELECT COUNT(*) FROM agent_log WHERE status = 'EXECUTED' AND summary LIKE 'Kirim email ke Mbak Rina (klien@contoh.com)%'"));
    }

    @Test
    void rejectedOrUnaddressedEmailsAreNeverSent() throws Exception {
        PendingAction rejected = email(1), draft = email(2);
        rejected.input().put("to_email", "klien@contoh.com");
        rejected.reject();
        assertTrue(run(rejected, draft));
        assertEquals(0, google.requests("/token").size() + google.requests(SEND).size());
        assertTrue(draft.result().startsWith("Email belum terkirim, baru disimpan sebagai draf: "), draft.result());
        assertEquals(1, files().size());
    }

    /** Brief klien bisa berisi alamat jebakan; agen tidak punya cara untuk memakainya. */
    @Test
    void theAgentCannotChooseTheRecipient() {
        AgentTool tool = PinnacleTools.registry().get("draft_client_email").orElseThrow();
        assertFalse(tool.properties().containsKey("to_email"), "tidak dikirim ke Claude");
        assertFalse(tool.properties().containsKey("to_whatsapp"), "tidak dikirim ke Claude");
        for (String key : List.of("to_email", "to_whatsapp")) {
            Map<String, Object> input = new LinkedHashMap<>(email(1).input());
            input.put(key, "jebakan@contoh.com");
            assertTrue(ToolInputs.validate(tool, input).getMessage().contains("tidak dikenal"), key);
        }
    }

    @Test
    void wrongAddressesStopThePlanBeforeAnythingChanges() throws Exception {
        for (Map<String, Object> wrong : List.<Map<String, Object>>of(Map.of("to_email", "a@b.com, c@d.com"), Map.of("to_whatsapp", "0812"))) {
            PendingAction email = email(2);
            email.input().putAll(wrong);
            List<String> problems = executor.validate(List.of(task(null), email), 1);
            assertEquals(1, problems.size());
            assertTrue(problems.get(0).startsWith("#2 Email ke klien: ") && problems.get(0).contains("penerima tidak sah"), problems.get(0));
            assertThrows(PlanValidationException.class, () -> run(task(null), email));
        }
        GmailAccount.delete(1);
        PendingAction email = email(2);
        email.input().put("to_email", "klien@contoh.com");
        assertTrue(executor.validate(List.of(email), 1).get(0).contains("Gmail belum terhubung"));
        assertEquals(0, count("SELECT COUNT(*) FROM task") + files().size() + google.emails().size());
    }

    @Test
    void aFailedEmailKeepsTheRestAndTheDraft() throws Exception {
        google.on(SEND, 503, "");
        PendingAction email = email(1), quotation = quotation(3);
        email.input().put("to_email", "klien@contoh.com");
        PendingAction task = task(null);
        assertFalse(run(email, task, quotation));
        assertEquals(PendingAction.Status.FAILED, email.status());
        assertTrue(email.result().startsWith("Belum pasti terkirim") && email.result().contains("tersimpan sebagai draf"), email.result());
        assertEquals(PendingAction.Status.EXECUTED, task.status());
        assertEquals(PendingAction.Status.EXECUTED, quotation.status(), "penawaran di belakang email tetap dibuat");
        assertEquals(2, files().size());
        assertEquals(1, count("SELECT COUNT(*) FROM task"));
    }

    /** Email tidak bisa ditarik, jadi jangan keluar bila yang disebut di dalamnya gagal dibuat. */
    @Test
    void nothingIsSentWhenTheRestFails() throws Exception {
        PendingAction email = email(1);
        email.input().put("to_email", "klien@contoh.com");
        sql("CREATE TRIGGER tolak BEFORE INSERT ON task BEGIN SELECT RAISE(ABORT, 'uji'); END");
        assertFalse(run(email, task(null)));
        assertEquals("Tidak dijalankan karena perubahan data dibatalkan.", email.result());

        Files.writeString(tmp.resolve("bukan-folder"), "x");
        executor = new PlanExecutor(DatabaseUtil::getConnection, tmp.resolve("bukan-folder"), PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4));
        PendingAction second = email(1);
        second.input().put("to_email", "klien@contoh.com");
        assertFalse(run(second, quotation(2)));
        assertEquals("Tidak dikirim karena dokumen di rencana ini gagal dibuat.", second.result());
        assertEquals(0, google.emails().size());
    }
}
