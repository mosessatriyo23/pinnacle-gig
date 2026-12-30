package com.rplbo.ukdw.todolistfix.controller;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.rplbo.ukdw.todolistfix.FxTestSupport;
import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.agent.AgentEvent;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static com.rplbo.ukdw.todolistfix.agent.ScriptedSender.toolUse;
import static com.rplbo.ukdw.todolistfix.controller.FormDialogs.*;
import static org.junit.jupiter.api.Assertions.*;

/** Seperti pengguna: meninjau rencana, menulis masukan, lalu meninjau rencana barunya. */
class RevisePlanTest {

    private static final String DIALOG = "Minta agen perbaiki rencana";

    @TempDir
    Path tmp;
    /** Jawaban Claude tiruan berikutnya; teks "putus" berarti koneksinya gagal. */
    private final BlockingQueue<String> replies = new LinkedBlockingQueue<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private Stage window;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        AgentSession.configure(() -> new AgentOrchestrator(this::answer, PinnacleTools.registry(), DatabaseUtil::getConnection, "claude-opus-5-5", tmp),
                () -> new PlanExecutor(DatabaseUtil::getConnection, tmp, PinnacleTools.registry()));
        window = fx(() -> {
            Stage stage = new Stage();
            stage.setOpacity(0);
            return stage;
        });
        useMainWindow(window);
    }

    @AfterEach
    void tearDown() throws Exception {
        replies.add("putus");
        SessionHelper.setCurrentUser(-1);
        if (window == null) return; // tanpa layar, setUp dilewati tetapi tearDown tetap berjalan
        useMainWindow(null);
        fx(() -> {
            List.copyOf(Window.getWindows()).forEach(Window::hide);
            AgentSession.configure(null, null);
            AgentSession.clear();
            return null;
        });
    }

    private BetaMessage answer(MessageCreateParams params) {
        requests.add(ObjectMappers.jsonMapper().valueToTree(params._body()).at("/messages/0/content").asText());
        try {
            String reply = replies.take();
            if (reply.equals("putus")) throw new com.anthropic.errors.AnthropicIoException("putus");
            return ObjectMappers.jsonMapper().readValue(reply, BetaMessage.class);
        } catch (InterruptedException | com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String message(String stopReason, String content) {
        return "{\"id\":\"m\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"claude-opus-5-5\",\"content\":[" + content
                + "],\"stop_reason\":\"" + stopReason + "\",\"stop_sequence\":null,\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";
    }

    private void willPropose(String title, String summary) {
        replies.add(message("tool_use", toolUse("t1", "create_task", "{\"title\":\"" + title + "\",\"deadline\":\"" + LocalDate.now().plusDays(8) + "\",\"estimated_hours\":6}")));
        willSay(summary);
    }

    private void willSay(String text) { replies.add(message("end_turn", "{\"type\":\"text\",\"text\":\"" + text + "\"}")); }

    @SuppressWarnings("unchecked")
    private <T extends Node> T node(String id) { return (T) window.getScene().getRoot().lookup("#" + id); }

    private String text(String id) throws Exception { return fx(() -> this.<Label>node(id).getText()); }

    private void click(String id) throws Exception {
        waitFor(id, () -> node(id) != null && node(id).isVisible() && !node(id).isDisabled());
        Platform.runLater(() -> this.<Button>node(id).fire());
    }

    /** Menjalankan agen dengan brief, lalu membuka Tinjau Rencana. */
    private void reviewFirstPlan() throws Exception {
        willPropose("Sketsa hari Minggu", "Rencana pertama.");
        fx(() -> {
            ShellSupport.agent();
            window.show();
            this.<TextArea>node("txtBrief").setText("Mau bikin logo");
            return null;
        });
        click("btnRun");
        openReview();
    }

    private void openReview() throws Exception {
        waitFor("agen selesai", () -> !AgentSession.isRunning());
        click("btnReview");
        waitFor("Tinjau Rencana", () -> node("btnRevise") != null);
    }

    private DialogPane openDialog() throws Exception {
        click("btnRevise");
        return dialog(DIALOG);
    }

    private void ask(String feedback) throws Exception {
        DialogPane pane = openDialog();
        fx(() -> {
            ((TextArea) pane.lookup("#revisionField")).setText(feedback);
            button(pane, ButtonBar.ButtonData.OK_DONE).fire();
            return null;
        });
        waitFor("halaman Agen AI", () -> node("txtBrief") != null);
    }

    private static List<String> titles() {
        return AgentSession.lastResult().pendingActions().stream().map(a -> String.valueOf(a.input().get("title"))).toList();
    }

    @Test
    void feedbackLeadsToANewPlanAndIsRememberedNextTime() throws Exception {
        reviewFirstPlan();
        willPropose("Sketsa hari Senin", "Tugas Minggu pindah ke Senin.");
        ask("Jangan kerja hari Minggu");
        openReview();
        assertEquals(List.of("Sketsa hari Senin"), titles());
        assertEquals("Tugas Minggu pindah ke Senin.", text("lblAgentSummary"));
        assertEquals("1 dari 1 aksi disetujui", text("lblSelection"));
        List<AgentEvent> trace = AgentSession.trace();
        int feedback = trace.stream().map(AgentEvent::type).toList().indexOf(AgentEvent.Type.FEEDBACK);
        assertTrue(feedback > 0, "langkah rencana pertama tetap tampil di atasnya");
        assertEquals("Jangan kerja hari Minggu", trace.get(feedback).message());
        assertEquals(0, count("SELECT COUNT(*) FROM task"), "belum ada data yang berubah");

        willPropose("Sketsa cepat", "Lebih cepat.");
        ask("Percepat");
        openReview();
        String last = requests.get(requests.size() - 1);
        assertTrue(last.contains("Mau bikin logo") && last.contains("Sketsa hari Senin") && !last.contains("Sketsa hari Minggu"), last);
        assertTrue(last.contains("1. Jangan kerja hari Minggu\n2. Percepat\n"), last);

        // Brief baru berarti rencana baru: masukan lama tidak ikut.
        fx(() -> { ShellSupport.agent(); return null; });
        willPropose("Tugas lain", "Rencana baru.");
        click("btnRun");
        openReview();
        willPropose("Tugas lain lagi", "Sudah.");
        ask("Tambah waktu");
        waitFor("agen selesai", () -> !AgentSession.isRunning());
        assertTrue(requests.get(requests.size() - 1).contains("<masukan_pengguna>\n1. Tambah waktu\n</masukan_pengguna>"));
    }

    @Test
    void emptyFeedbackIsNotSent() throws Exception {
        reviewFirstPlan();
        int sent = requests.size();
        DialogPane pane = openDialog();
        fx(() -> {
            ((TextArea) pane.lookup("#revisionField")).setText("  \n ");
            button(pane, ButtonBar.ButtonData.OK_DONE).fire();
            return null;
        });
        assertEquals("Tulis dulu apa yang perlu diubah.", fx(() -> FormDialogs.message(pane)));
        fx(() -> { button(pane, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });
        assertEquals(sent, requests.size());
        assertEquals(List.of("Sketsa hari Minggu"), titles());
    }

    /** Rencana lama, centangnya, dan masukannya tidak boleh hilang hanya karena internet putus. */
    @Test
    void aFailedRevisionKeepsThePlanAndTheFeedback() throws Exception {
        reviewFirstPlan();
        AgentRunResult before = AgentSession.lastResult();
        fx(() -> { before.pendingActions().get(0).reject(); return null; });
        replies.add("putus");
        ask("Jangan kerja hari Minggu");
        waitFor("gagal", () -> !AgentSession.isRunning());
        assertEquals("Gagal", text("lblRunStatus"));
        assertTrue(text("lblStats").startsWith("Rencana sebelumnya masih ada."), text("lblStats"));
        assertEquals("Tinjau rencana (1 aksi)", fx(() -> this.<Button>node("btnReview").getText()));

        openReview();
        assertSame(before, AgentSession.lastResult());
        assertEquals(PendingAction.Status.REJECTED, before.pendingActions().get(0).status());
        DialogPane pane = openDialog();
        assertEquals("Jangan kerja hari Minggu", fx(() -> ((TextArea) pane.lookup("#revisionField")).getText()));

        willPropose("Sketsa hari Senin", "Sudah.");
        fx(() -> { button(pane, ButtonBar.ButtonData.OK_DONE).fire(); return null; });
        waitFor("rencana baru", () -> !AgentSession.isRunning() && AgentSession.lastResult() != before);
        assertEquals("Rencana siap ditinjau", text("lblRunStatus"));
        assertTrue(requests.get(requests.size() - 1).contains("<masukan_pengguna>\n1. Jangan kerja hari Minggu\n</masukan_pengguna>"), "masukan yang gagal tidak tercatat dua kali");
    }

    @Test
    void stoppingOrAnswersWithoutProposalsKeepThePlan() throws Exception {
        reviewFirstPlan();
        AgentRunResult before = AgentSession.lastResult();
        ask("Jangan kerja hari Minggu");
        assertTrue(text("lblStats").startsWith("Agen sedang memperbaiki rencana sesuai masukanmu."), text("lblStats"));
        click("btnStop");
        waitFor("berhenti", () -> !AgentSession.isRunning());
        assertEquals("Dihentikan", text("lblRunStatus"));
        assertSame(before, AgentSession.lastResult());

        willSay("Jawaban untuk permintaan yang dihentikan.");
        openReview();
        willSay("Masukannya tidak bisa dipenuhi.");
        ask("Selesai kemarin");
        waitFor("dijawab", () -> !AgentSession.isRunning());
        assertEquals("Rencana tidak berubah", text("lblRunStatus"));
        assertSame(before, AgentSession.lastResult());
        assertTrue(AgentSession.trace().stream().anyMatch(e -> "Masukannya tidak bisa dipenuhi.".equals(e.message())), "alasannya tampil di jejak");
    }

    @Test
    void anExecutedPlanCannotBeRevised() throws Exception {
        reviewFirstPlan();
        AgentRunResult result = AgentSession.lastResult();
        AgentSession.executor().execute(result.runId(), result.pendingActions(), 1, false);
        fx(() -> AgentSession.finishExecution(AgentSession.startExecution(), true));
        waitFor("terkunci", () -> !node("btnRevise").isVisible());
    }

    /** Ringkasan agen yang panjang tidak boleh mendesak tombolnya keluar dari layar laptop kecil. */
    @Test
    void theButtonFitsNextToALongSummary() throws Exception {
        reviewFirstPlan();
        AgentRunResult r = AgentSession.lastResult();
        fx(() -> AgentSession.finishRun(AgentSession.startRun(), new AgentRunResult("r", AgentRunResult.Status.COMPLETED,
                "Kalimat ringkasan yang cukup panjang dari agen. ".repeat(9).trim(), r.pendingActions(), 1, 1, 1, null)));
        for (double[] size : new double[][]{{1093, 576}, {1536, 816}}) {
            fx(() -> {
                Screen s = FxTestSupport.load("reviewplan", size[0], size[1]);
                assertEquals(List.of(), cutOffTexts(s.root()));
                for (String id : List.of("btnRevise", "btnExecute")) {
                    Node n = s.node(id);
                    var b = n.localToScene(n.getLayoutBounds());
                    assertTrue(b.getMaxX() <= size[0] && b.getMaxY() <= size[1], id + " di luar layar: " + b);
                }
                double list = s.<Node>node("actionList").getParent().getLayoutBounds().getHeight();
                assertTrue(list > 120, "daftar usulan tinggal " + list);
                return null;
            });
        }
    }
}
