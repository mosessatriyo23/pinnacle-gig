package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentEvent;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.function.Supplier;

/**
 * State agen yang dibagi antara layar Agent Workspace dan Review Plan selama aplikasi berjalan:
 * brief terakhir, jejak agen, dan hasil run (aksi yang menunggu persetujuan).
 */
public final class AgentSession {

    private static Supplier<AgentOrchestrator> orchestratorFactory = AgentOrchestrator::createDefault;
    private static Supplier<PlanExecutor> executorFactory = () -> new PlanExecutor(
            DatabaseUtil::getConnection, PinnacleTools.defaultOutputDir(), PinnacleTools.registry());

    private static AgentOrchestrator orchestrator;
    private static PlanExecutor executor;

    private static final ObservableList<AgentEvent> trace = FXCollections.observableArrayList();
    private static String brief = "";
    private static AgentRunResult lastResult;
    private static final javafx.beans.property.BooleanProperty running = new javafx.beans.property.SimpleBooleanProperty(false);
    private static boolean executed;
    private static long runStartedAt;

    private AgentSession() {}

    /** Untuk pengujian/demo: ganti sumber orchestrator dan executor. */
    public static void configure(Supplier<AgentOrchestrator> orchestrators, Supplier<PlanExecutor> executors) {
        orchestratorFactory = orchestrators;
        executorFactory = executors;
        orchestrator = null;
        executor = null;
    }

    /** Membuat klien Claude saat pertama dipakai. Melempar exception bila kredensial belum diatur. */
    static synchronized AgentOrchestrator orchestrator() {
        if (orchestrator == null) orchestrator = orchestratorFactory.get();
        return orchestrator;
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
    static void setExecuted(boolean value) { executed = value; }

    static long runStartedAt() { return runStartedAt; }

    /**
     * Naik setiap kali run baru dimulai atau sesi dibersihkan (logout). Hasil dan jejak dari run
     * yang dimulai sebelum logout membawa generasi lama, sehingga diabaikan dan tidak pernah
     * muncul di sesi pengguna berikutnya.
     */
    private static long generation;

    static long startRun() {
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

    /** Dipanggil saat logout supaya data pengguna lain tidak terlihat. */
    public static void clear() {
        generation++;
        trace.clear();
        brief = "";
        lastResult = null;
        running.set(false);
        executed = false;
    }
}
