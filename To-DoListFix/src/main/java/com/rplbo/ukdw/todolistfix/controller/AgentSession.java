package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentEvent;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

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

    private static AgentOrchestrator orchestrator;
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
        orchestrator = null;
        executor = null;
    }

    /** Membuat klien Claude saat pertama dipakai. Melempar exception bila kredensial belum diatur. */
    static synchronized AgentOrchestrator orchestrator() {
        if (orchestrator == null) orchestrator = orchestratorFactory.get();
        return orchestrator;
    }

    /** Agen bisa dijalankan: kredensial Claude sudah diatur, atau agennya diganti pengujian. */
    static boolean isAiActive() {
        return aiProblem() == null;
    }

    /** Penyebab agen belum bisa dijalankan, untuk pengguna; null bila siap. */
    static String aiProblem() {
        return orchestratorFactory != CLAUDE ? null : ClaudeClientFactory.problem();
    }

    /** Run berikutnya memakai pengaturan AI terbaru. Run yang sedang berjalan tidak terganggu. */
    static synchronized void reconnect() {
        orchestrator = null;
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
        cancelSignal.set(true);
        cancelSignal = new AtomicBoolean();
        generation++;
        runStartedAt = System.currentTimeMillis();
        trace.clear();
        lastResult = null;
        executed = false;
        running.set(true);
        return generation;
    }

    static void addTrace(long runGeneration, AgentEvent event) {
        if (runGeneration == generation) trace.add(event);
    }

    /** Mengembalikan false bila hasilnya diabaikan karena sesi sudah berganti. */
    static boolean finishRun(long runGeneration, AgentRunResult result) {
        if (runGeneration != generation) return false;
        lastResult = result;
        running.set(false);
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
        lastResult = new AgentRunResult("-", AgentRunResult.Status.CANCELLED, "", List.of(), 0, 0,
                System.currentTimeMillis() - runStartedAt, null);
        running.set(false);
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
        lastResult = null;
        running.set(false);
        executed = false;
        executing.set(false);
    }
}
