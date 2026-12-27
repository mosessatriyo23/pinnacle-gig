package com.rplbo.ukdw.todolistfix.agent;

import java.time.Instant;

/** Satu baris di panel Agent Trace. */
public record AgentEvent(Type type, String toolName, RiskLevel risk, String message, Instant at) {

    public enum Type {
        STARTED,      // run dimulai
        PLAN,         // agen memecah tugas (submit_plan)
        TOOL_RESULT,  // tool READ dijalankan
        HELD,         // aksi WRITE/EXTERNAL ditahan, masuk antrean
        TOOL_ERROR,   // input tool salah / gagal, dikirim balik ke agen
        MODEL_TEXT,   // teks dari agen (ringkasan akhir)
        DONE,         // run selesai
        ERROR,        // API gagal / ditolak
        CANCELLED     // dihentikan pengguna
    }

    public static AgentEvent of(Type type, String toolName, RiskLevel risk, String message) {
        return new AgentEvent(type, toolName, risk, message, Instant.now());
    }
}
