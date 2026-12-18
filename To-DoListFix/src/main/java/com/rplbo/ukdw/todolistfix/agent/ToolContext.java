package com.rplbo.ukdw.todolistfix.agent;

import java.nio.file.Path;
import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Data yang dibutuhkan tool saat dijalankan. */
public final class ToolContext {
    private final int userId;
    private final Connection connection;
    private final Path outputDir;
    private final List<PendingAction> planned;
    private final Map<String, Object> undoData = new LinkedHashMap<>();

    public ToolContext(int userId, Connection connection, Path outputDir) {
        this(userId, connection, outputDir, List.of());
    }

    /**
     * @param planned aksi yang sudah direncanakan sebelum aksi ini (dalam run yang sama, atau yang
     *                disetujui lebih dulu saat eksekusi). Dipakai untuk cek ketergantungan, misalnya
     *                create_task yang merujuk proyek dari create_project di rencana yang sama.
     */
    public ToolContext(int userId, Connection connection, Path outputDir, List<PendingAction> planned) {
        this.userId = userId;
        this.connection = connection;
        this.outputDir = outputDir;
        this.planned = planned;
    }

    public int userId() { return userId; }
    public Connection connection() { return connection; }
    public Path outputDir() { return outputDir; }
    public List<PendingAction> planned() { return planned; }

    /** Dipanggil handler WRITE untuk menyimpan data yang dibutuhkan undo (misalnya deadline lama). */
    public void recordUndo(String key, Object value) { undoData.put(key, value); }
    public Map<String, Object> undoData() { return undoData; }
}
