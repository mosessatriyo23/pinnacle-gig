package com.rplbo.ukdw.todolistfix.controller;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.beta.messages.BetaMessage;
import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.AgentTool;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Menghentikan agen dan menjalankan rencana tanpa membekukan layar. */
class AgentStopTest {

    @TempDir
    Path tmp;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicInteger closed = new AtomicInteger();
    private final Semaphore replies = new Semaphore(0);
    private boolean ready;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        ready = true;
        useTemporaryDatabase(tmp);
        // Claude tiruan yang selalu minta tool lagi, dan baru menjawab setelah diizinkan test.
        AgentOrchestrator.MessageSender sender = params -> {
            calls.incrementAndGet();
            replies.acquireUninterruptibly();
            return listProjects();
        };
        AgentSession.configure(
                () -> new AgentOrchestrator(sender, PinnacleTools.registry(), DatabaseUtil::getConnection, "claude-opus-5-5", tmp, closed::incrementAndGet),
                () -> new PlanExecutor(DatabaseUtil::getConnection, tmp, PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4)));
    }

    @AfterEach
    void tearDown() throws Exception {
        replies.release(100);
        if (Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.getName().equals("pinnacle-agent"))) Thread.sleep(200);
        // Tanpa layar setUp dilewati, tetapi tearDown tetap dipanggil.
        if (ready) fx(() -> { AgentSession.clear(); return null; });
        SessionHelper.setCurrentUser(-1);
    }

    private static BetaMessage listProjects() {
        try {
            return ObjectMappers.jsonMapper().readValue("{\"id\":\"m\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"claude-opus-5-5\","
                    + "\"content\":[{\"type\":\"tool_use\",\"id\":\"t\",\"name\":\"list_projects\",\"input\":{}}],\"stop_reason\":\"tool_use\","
                    + "\"stop_sequence\":null,\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}", BetaMessage.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Screen startAgent() throws Exception {
        Screen s = fx(() -> {
            Screen screen = load("agent");
            screen.<TextArea>node("txtBrief").setText("Mau bikin logo");
            screen.<Button>node("btnRun").fire();
            return screen;
        });
        waitFor("panggilan pertama", () -> calls.get() == 1);
        return s;
    }

    /** Memberi kesempatan worker lama untuk (keliru) memanggil Claude lagi. */
    private void assertNoMoreCalls() throws Exception {
        replies.release(20);
        long end = System.currentTimeMillis() + 5_000;
        while (Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.getName().equals("pinnacle-agent"))
                && System.currentTimeMillis() < end) Thread.sleep(20);
        assertEquals(1, calls.get(), "tidak ada panggilan Claude baru setelah dihentikan");
        assertEquals(1, closed.get(), "N-29: koneksi ke Claude dilepas setelah run selesai");
    }

    @Test
    void stopButtonEndsTheRunImmediately() throws Exception {
        Screen s = startAgent();
        Button stop = s.node("btnStop");
        assertTrue(fx(stop::isVisible));
        fx(() -> { stop.fire(); return null; });

        assertEquals("Dihentikan", fx(() -> s.<Label>node("lblRunStatus").getText()));
        assertFalse(fx(stop::isVisible));
        assertFalse(fx(() -> s.<Button>node("btnRun").isDisabled()), "agen bisa dijalankan lagi");
        assertNoMoreCalls();
        assertEquals("Dihentikan", fx(() -> s.<Label>node("lblRunStatus").getText()));
        assertEquals(AgentRunResult.Status.CANCELLED, AgentSession.lastResult().status());
    }

    @Test
    void logoutStopsTheRun() throws Exception {
        startAgent();
        fx(() -> { AgentSession.clear(); return null; });
        assertNoMoreCalls();
        assertNull(AgentSession.lastResult());
    }

    private static PendingAction createTask() {
        AgentTool tool = PinnacleTools.registry().get("create_task").orElseThrow();
        return new PendingAction(1, tool, Map.of("title", "Sketsa logo", "deadline", "2027-01-12", "estimated_hours", 6), "Tugas");
    }

    @Test
    void planRunsInTheBackgroundWithButtonsLocked() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger connections = new AtomicInteger();
        PlanExecutor slow = new PlanExecutor(() -> {
            if (!javafx.application.Platform.isFxApplicationThread()) {
                connections.incrementAndGet();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            return DatabaseUtil.getConnection();
        }, tmp, PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4));
        AgentSession.configure(() -> null, () -> slow);

        Screen s = fx(() -> {
            PendingAction action = createTask();
            AgentSession.finishRun(AgentSession.startRun(), new AgentRunResult("r1", AgentRunResult.Status.COMPLETED, "ok",
                    List.of(action), 1, 1, 10, null));
            Screen screen = load("reviewplan");
            screen.<ReviewPlanController>controller().execute(1, false);
            return screen;
        });
        Button execute = s.node("btnExecute");
        waitFor("eksekusi berjalan di latar", () -> connections.get() == 1);
        assertTrue(fx(execute::isDisabled), "tombol terkunci selama proses");
        assertTrue(fx(() -> s.<javafx.scene.layout.VBox>node("actionList").isDisabled()));

        release.countDown();
        waitFor("rencana selesai", AgentSession::isExecuted);
        assertEquals(1, count("SELECT COUNT(*) FROM task"));
        assertEquals("Rencana berhasil dijalankan", fx(() -> s.<Label>node("lblResultTitle").getText()));
        assertFalse(fx(execute::isVisible));
    }
}
