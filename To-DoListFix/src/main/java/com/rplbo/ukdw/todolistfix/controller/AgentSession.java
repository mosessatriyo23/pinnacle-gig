package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentEvent;
import com.rplbo.ukdw.todolistfix.agent.AgentListener;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.PlanRevision;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * State agen yang dibagi antara layar Agent Workspace dan Review Plan selama aplikasi berjalan:
 * brief terakhir, jejak agen, dan hasil run (aksi yang menunggu persetujuan).
 */
public final class AgentSession {

    private static final Supplier<AgentOrchestrator> CLAUDE = AgentOrchestrator::createDefault;
    private static Supplier<AgentOrchestrator> orchestratorFactory = CLAUDE;
    private static final Supplier<PlanExecutor> DATABASE = () -> new PlanExecutor(
            DatabaseUtil::getConnection, PinnacleTools.defaultOutputDir(), PinnacleTools.registry());
    private static Supplier<PlanExecutor> executorFactory = DATABASE;

    private static PlanExecutor executor;

    private static final ObservableList<AgentEvent> trace = FXCollections.observableArrayList();
    private static String brief = "";
    private static AgentRunResult lastResult;
    private static final javafx.beans.property.BooleanProperty running = new javafx.beans.property.SimpleBooleanProperty(false);
    private static boolean executed;
    private static long runStartedAt;

    private AgentSession() {}

    /** Untuk pengujian/demo: ganti sumber orchestrator dan executor; null mengembalikan yang asli. */
    public static void configure(Supplier<AgentOrchestrator> orchestrators, Supplier<PlanExecutor> executors) {
        orchestratorFactory = orchestrators != null ? orchestrators : CLAUDE;
        executorFactory = executors != null ? executors : DATABASE;
        executor = null;
    }

    /**
     * Agen untuk satu run, memakai pengaturan AI yang terbaru. Tutup setelah run-nya selesai.
     * Melempar exception bila kredensial belum diatur.
     */
    static AgentOrchestrator newOrchestrator() {
        return orchestratorFactory.get();
    }

    /** Agen bisa dijalankan: kredensial Claude sudah diatur, atau agennya diganti pengujian. */
    static boolean isAiActive() {
        return aiProblem() == null;
    }

    /** Penyebab agen belum bisa dijalankan, untuk pengguna; null bila siap. */
    static String aiProblem() {
        return orchestratorFactory != CLAUDE ? null : ClaudeClientFactory.problem();
    }

    static synchronized PlanExecutor executor() {
        if (executor == null) executor = executorFactory.get();
        return executor;
    }

    static ObservableList<AgentEvent> trace() { return trace; }
    static String brief() { return brief; }
    static void setBrief(String value) { brief = value == null ? "" : value; }
    static AgentRunResult lastResult() { return lastResult; }
    public static boolean isRunning() { return running.get(); }
    static javafx.beans.property.ReadOnlyBooleanProperty runningProperty() { return running; }
    static boolean isExecuted() { return executed; }

    static long runStartedAt() { return runStartedAt; }

    /**
     * Naik setiap kali run baru dimulai atau sesi dibersihkan (logout). Hasil dan jejak dari run
     * yang dimulai sebelum logout membawa generasi lama, sehingga diabaikan dan tidak pernah
     * muncul di sesi pengguna berikutnya.
     */
    private static long generation;
    /** Tanda batal milik run terakhir; setiap run punya tandanya sendiri. */
    private static AtomicBoolean cancelSignal = new AtomicBoolean();

    static long startRun() {
        trace.clear();
        forgetRevisions();
        runBrief = brief.trim();
        return begin();
    }

    private static long begin() {
        cancelSignal.set(true);
        cancelSignal = new AtomicBoolean();
        generation++;
        runStartedAt = System.currentTimeMillis();
        lastResult = null;
        executed = false;
        running.set(true);
        return generation;
    }

    /** Pekerjaan agen di background thread. */
    @FunctionalInterface
    interface Job {
        AgentRunResult run(AgentOrchestrator agent, AgentListener listener, BooleanSupplier cancelled);
    }

    /** Mengerjakan run yang baru dimulai di background thread, lalu mencatat jejak dan hasilnya. */
    static void launch(long run, Job job) {
        BooleanSupplier cancelled = cancelled();
        Task<AgentRunResult> task = new Task<>() {
            @Override
            protected AgentRunResult call() {
                try (AgentOrchestrator agent = newOrchestrator()) {
                    return job.run(agent, event -> Platform.runLater(() -> addTrace(run, event)), cancelled);
                }
            }
        };
        long started = System.currentTimeMillis();
        task.setOnSucceeded(e -> finishRun(run, task.getValue()));
        task.setOnFailed(e -> {
            AppLog.error("Agen tidak bisa dijalankan", task.getException());
            String message = "Agen berhenti karena kesalahan di aplikasi. Coba jalankan lagi." + AppLog.locationHint();
            addTrace(run, AgentEvent.of(AgentEvent.Type.ERROR, null, null, message));
            finishRun(run, new AgentRunResult("-", AgentRunResult.Status.FAILED, "", List.of(), 0, 0,
                    System.currentTimeMillis() - started, message));
        });
        Thread worker = new Thread(task, "pinnacle-agent");
        worker.setDaemon(true);
        worker.start();
    }

    // ---- memperbaiki rencana sesuai masukan pengguna

    /** Brief yang dipakai rencana sekarang; isi kolom brief bisa sudah diubah setelahnya. */
    private static String runBrief = "";
    /** Rencana yang sedang diperbaiki; tetap dipakai bila perbaikannya gagal. Null bila tidak sedang memperbaiki. */
    private static AgentRunResult planInRevision;
    private static AgentRunResult failedRevision;
    /** Masukan yang sudah dipakai rencana sekarang, supaya tidak dilupakan agen di perbaikan berikutnya. */
    private static List<String> feedback = List.of();
    private static String feedbackDraft = "";

    private static void forgetRevisions() {
        planInRevision = null;
        failedRevision = null;
        feedback = List.of();
        feedbackDraft = "";
    }

    /** Meminta agen menyusun ulang rencana yang sedang ditinjau. Jejak lamanya tetap tampil di atas. */
    static void revise(String request, int userId) {
        AgentRunResult plan = lastResult;
        List<String> all = new ArrayList<>(feedback);
        all.add(request);
        PlanRevision revision = new PlanRevision(plan.pendingActions(), all);
        String usedBrief = runBrief;
        planInRevision = plan;
        failedRevision = null;
        feedbackDraft = request;
        long run = begin();
        addTrace(run, AgentEvent.of(AgentEvent.Type.FEEDBACK, null, null, request));
        launch(run, (agent, listener, cancelled) -> agent.revise(usedBrief, revision, userId, LocalDate.now(), listener, cancelled));
    }

    static boolean isRevising() { return isRunning() && planInRevision != null; }

    /** Perbaikan terakhir yang tidak menghasilkan rencana baru, sehingga rencana sebelumnya masih berlaku; atau null. */
    static AgentRunResult failedRevision() { return failedRevision; }

    /** Masukan yang belum dipenuhi, supaya tidak perlu diketik ulang. */
    static String feedbackDraft() { return feedbackDraft; }

    private static void settle(AgentRunResult result) {
        if (planInRevision == null) {
            lastResult = result;
        } else if (result.status() == AgentRunResult.Status.COMPLETED && result.hasPendingActions()) {
            lastResult = result;
            List<String> all = new ArrayList<>(feedback);
            all.add(feedbackDraft);
            feedback = List.copyOf(all);
            feedbackDraft = "";
        } else {
            lastResult = planInRevision;
            failedRevision = result;
        }
        planInRevision = null;
        running.set(false);
    }

    static void addTrace(long runGeneration, AgentEvent event) {
        if (runGeneration == generation) trace.add(event);
    }

    /** Mengembalikan false bila hasilnya diabaikan karena sesi sudah berganti. */
    static boolean finishRun(long runGeneration, AgentRunResult result) {
        if (runGeneration != generation) return false;
        settle(result);
        return true;
    }

    /** Tanda batal untuk run yang baru dimulai; aman dibaca dari thread agen. */
    static BooleanSupplier cancelled() {
        return cancelSignal::get;
    }

    /**
     * Menghentikan run yang sedang berjalan. Layar langsung bebas dipakai lagi; permintaan yang sudah
     * terkirim ke Claude dibiarkan selesai di latar, hasilnya diabaikan, dan tidak ada permintaan baru.
     */
    static void cancelRun() {
        if (!isRunning()) return;
        addTrace(generation, AgentEvent.of(AgentEvent.Type.CANCELLED, null, null, "Tidak ada data yang berubah."));
        cancelSignal.set(true);
        generation++;
        settle(new AgentRunResult("-", AgentRunResult.Status.CANCELLED, "", List.of(), 0, 0,
                System.currentTimeMillis() - runStartedAt, null));
    }

    // ---- menjalankan rencana yang disetujui

    private static final javafx.beans.property.BooleanProperty executing = new javafx.beans.property.SimpleBooleanProperty(false);

    public static boolean isExecuting() { return executing.get(); }
    static javafx.beans.property.ReadOnlyBooleanProperty executingProperty() { return executing; }

    static long startExecution() {
        executing.set(true);
        return generation;
    }

    /**
     * @param finished false bila rencana tidak jadi dijalankan, sehingga masih bisa diperbaiki dan dicoba lagi.
     * @return false bila sesinya sudah berganti (misalnya logout), jadi hasilnya jangan ditampilkan.
     */
    static boolean finishExecution(long runGeneration, boolean finished) {
        if (runGeneration != generation) return false;
        if (finished) executed = true;
        executing.set(false);
        return true;
    }

    /** Dipanggil saat logout dan keluar: hentikan agen, dan jangan tampilkan data ke pengguna berikutnya. */
    public static void clear() {
        cancelSignal.set(true);
        generation++;
        trace.clear();
        brief = "";
        runBrief = "";
        forgetRevisions();
        lastResult = null;
        running.set(false);
        executed = false;
        executing.set(false);
    }
}
