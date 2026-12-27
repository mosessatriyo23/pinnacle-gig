package com.rplbo.ukdw.todolistfix.agent;

import java.util.List;

/** Hasil satu kali run agen. Belum ada data yang berubah sampai pendingActions dieksekusi. */
public record AgentRunResult(
        String runId,
        Status status,
        String finalText,
        List<PendingAction> pendingActions,
        int iterations,
        int toolCalls,
        long durationMs,
        String error) {

    public enum Status {
        COMPLETED,  // agen selesai menyusun rencana
        PARTIAL,    // batas iterasi / token tercapai, rencana parsial
        FAILED,     // API error atau permintaan ditolak
        CANCELLED   // dihentikan pengguna, logout, atau aplikasi ditutup
    }

    public boolean hasPendingActions() {
        return pendingActions != null && !pendingActions.isEmpty();
    }
}
