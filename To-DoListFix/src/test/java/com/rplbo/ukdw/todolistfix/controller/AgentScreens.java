package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentEvent;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.ScriptedSender;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.fx;
import static com.rplbo.ukdw.todolistfix.agent.ScriptedSender.toolUse;

/** Mengisi layar agen dengan hasil Claude tiruan. Butuh tugas id 2 milik pengguna 1. */
public final class AgentScreens {

    private AgentScreens() {}

    /** Rencana berisi keempat jenis usulan, satu kesalahan agen, dan satu run yang gagal di jejaknya. */
    public static AgentRunResult showPlan(Path dir) throws Exception {
        AgentSession.configure(null, () -> new PlanExecutor(DatabaseUtil::getConnection, dir.resolve("out"), PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4)));
        ScriptedSender claude = new ScriptedSender()
                .reply("tool_use", "[" + toolUse("t1", "submit_plan", "{\"steps\":[\"Baca brief\"]}") + "," + toolUse("t2", "list_tasks", "{}")
                        + "," + toolUse("t3", "delete_task", "{}")
                        + "," + toolUse("t4", "create_project", "{\"name\":\"Branding\",\"client_name\":\"Kopi Senja\"}")
                        + "," + toolUse("t5", "reschedule_task", "{\"task_id\":2,\"new_deadline\":\"2027-01-22\",\"reason\":\"penuh\"}")
                        + "," + toolUse("t6", "generate_quotation", "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding\","
                        + "\"items\":[{\"description\":\"Logo\",\"amount\":2000000}]}") + "]")
                .reply("end_turn", "[{\"type\":\"text\",\"text\":\"Rencana siap.\"}]");
        List<AgentEvent> events = new ArrayList<>();
        AgentRunResult result = new AgentOrchestrator(claude, PinnacleTools.registry(), DatabaseUtil::getConnection, "uji", dir.resolve("out"))
                .run("brief", 1, LocalDate.of(2027, 1, 4), events::add);
        events.add(AgentEvent.of(AgentEvent.Type.FEEDBACK, null, null, "Jangan ada kerja hari Minggu."));
        events.add(AgentEvent.of(AgentEvent.Type.CANCELLED, null, null, "Tidak ada data yang berubah."));
        events.add(AgentEvent.of(AgentEvent.Type.ERROR, null, null, "Koneksi terputus."));
        fx(() -> {
            long run = AgentSession.startRun();
            events.forEach(e -> AgentSession.addTrace(run, e));
            return AgentSession.finishRun(run, result);
        });
        return result;
    }

    public static void rejectFirstAndRun() throws Exception {
        AgentRunResult result = AgentSession.lastResult();
        result.pendingActions().forEach(PendingAction::approve);
        result.pendingActions().get(0).reject();
        AgentSession.executor().execute(result.runId(), result.pendingActions(), 1, true);
        fx(() -> AgentSession.finishExecution(AgentSession.startExecution(), true));
    }

    public static void clear() {
        AgentSession.configure(null, null);
        AgentSession.clear();
    }
}
