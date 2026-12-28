package com.rplbo.ukdw.todolistfix.agent;

import java.util.List;

/**
 * Hasil satu kali run agen. Belum ada data yang berubah sampai pendingActions dieksekusi.
 *
 * @param usage token yang dipakai semua permintaan di run ini
 */
public record AgentRunResult(
        String runId,
        Status status,
        String finalText,
        List<PendingAction> pendingActions,
        int iterations,
        int toolCalls,
        long durationMs,
        String error,
        TokenUsage usage) {

    public AgentRunResult(String runId, Status status, String finalText, List<PendingAction> pendingActions, int iterations,
                          int toolCalls, long durationMs, String error) {
        this(runId, status, finalText, pendingActions, iterations, toolCalls, durationMs, error, TokenUsage.NONE);
    }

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
