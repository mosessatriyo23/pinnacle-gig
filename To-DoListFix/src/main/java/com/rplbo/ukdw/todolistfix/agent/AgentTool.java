package com.rplbo.ukdw.todolistfix.agent;

import java.util.List;
import java.util.Map;

/** Satu kemampuan yang bisa dipanggil agen lewat tool_use. */
public interface AgentTool {
    String name();

    String description();

    RiskLevel risk();

    /** Properti JSON Schema untuk input tool (nama -> skema). */
    Map<String, Object> properties();

    List<String> required();

    /**
     * Isian yang hanya boleh diisi pengguna di layar Tinjau Rencana, misalnya alamat tujuan. Tidak dikirim ke Claude,
     * dan usulan agen yang mengisinya ditolak: teks dari klien tidak boleh menentukan ke mana sebuah pesan dikirim.
     */
    default Map<String, Object> userProperties() {
        return Map.of();
    }

    /** Aksi ini langsung sampai ke orang lain dan tidak bisa ditarik. */
    default boolean sends(Map<String, Object> input) {
        return false;
    }

    /**
     * Kalimat singkat untuk layar Review Plan. Dipanggil saat agen mengusulkan aksi,
     * jadi kesalahan input (tanggal salah, task tidak ada) langsung dikembalikan ke agen.
     */
    String summarize(ToolContext ctx, Map<String, Object> input) throws Exception;

    /**
     * Syarat yang hanya bisa dipenuhi pengguna, misalnya profil yang belum diisi. Diperiksa di layar Review Plan dan
     * sebelum rencana dijalankan, bukan saat agen mengusulkan. Masalahnya dilempar sebagai IllegalStateException.
     */
    default void checkReady(ToolContext ctx, Map<String, Object> input) throws Exception {}

    /** Menjalankan tool. READ: langsung. WRITE/EXTERNAL: hanya setelah disetujui. */
    String execute(ToolContext ctx, Map<String, Object> input) throws Exception;

    /** Bisa dibatalkan? Data undo disimpan handler lewat ctx.recordUndo(). */
    default boolean undoable() {
        return false;
    }

    /** Membatalkan aksi yang sudah dieksekusi, memakai data dari ctx.recordUndo(). */
    default String undo(ToolContext ctx, Map<String, Object> undoData) throws Exception {
        throw new UnsupportedOperationException("Aksi \"" + AgentText.tool(name()) + "\" tidak bisa dibatalkan.");
    }
}
