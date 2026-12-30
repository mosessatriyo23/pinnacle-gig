package com.rplbo.ukdw.todolistfix.agent;

import java.time.Instant;

/**
 * Satu baris di panel jejak agen.
 *
 * @param message kalimat untuk pengguna
 * @param detail  isi teknis (nama tool, input, JSON) yang baru tampil bila dibuka; null bila tidak ada
 */
public record AgentEvent(Type type, String toolName, RiskLevel risk, String message, String detail, Instant at) {

    public enum Type {
        FEEDBACK,     // masukan pengguna untuk rencana sebelumnya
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
        return of(type, toolName, risk, message, null);
    }

    public static AgentEvent of(Type type, String toolName, RiskLevel risk, String message, String detail) {
        return new AgentEvent(type, toolName, risk, message, detail, Instant.now());
    }
}
