package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentEvent;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Hasil agen dari sesi sebelum logout tidak boleh muncul di sesi pengguna berikutnya. */
class AgentSessionTest {

    private static AgentRunResult result(String finalText) {
        return new AgentRunResult("run", AgentRunResult.Status.COMPLETED, finalText, List.of(), 1, 0, 10, null);
    }

    @AfterEach
    void tearDown() {
        AgentSession.clear();
    }

    @Test
    void resultOfTheCurrentRunIsKept() {
        long run = AgentSession.startRun();
        AgentSession.addTrace(run, AgentEvent.of(AgentEvent.Type.ERROR, null, null, "jejak"));
        assertTrue(AgentSession.finishRun(run, result("rencana A")));
        assertEquals("rencana A", AgentSession.lastResult().finalText());
        assertEquals(1, AgentSession.trace().size());
        assertFalse(AgentSession.isRunning());
    }

    @Test
    void runStartedBeforeLogoutIsDiscarded() {
        long run = AgentSession.startRun();   // pengguna A menjalankan agen
        AgentSession.clear();                 // A logout di tengah run, lalu B login
        AgentSession.addTrace(run, AgentEvent.of(AgentEvent.Type.ERROR, null, null, "jejak A"));
        assertFalse(AgentSession.finishRun(run, result("rencana A")));
        assertNull(AgentSession.lastResult(), "Tinjau Rencana kosong untuk B");
        assertTrue(AgentSession.trace().isEmpty());
        assertFalse(AgentSession.isRunning());
    }
}
