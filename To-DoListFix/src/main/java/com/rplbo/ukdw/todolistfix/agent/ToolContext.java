package com.rplbo.ukdw.todolistfix.agent;

import com.rplbo.ukdw.todolistfix.util.DateText;

import java.nio.file.Path;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Data yang dibutuhkan tool saat dijalankan. */
public final class ToolContext {
    private final int userId;
    private final Connection connection;
    private final Path outputDir;
    private final List<PendingAction> planned;
    private final LocalDate today;
    private final boolean forAgent;
    private final Map<String, Object> undoData = new LinkedHashMap<>();

    public ToolContext(int userId, Connection connection, Path outputDir) {
        this(userId, connection, outputDir, List.of(), LocalDate.now());
    }

    /**
     * @param planned aksi yang sudah direncanakan sebelum aksi ini (dalam run yang sama, atau yang
     *                disetujui lebih dulu saat eksekusi). Dipakai untuk cek ketergantungan, misalnya
     *                create_task yang merujuk proyek dari create_project di rencana yang sama.
     * @param today   tanggal sebelum ini dianggap sudah lewat
     */
    public ToolContext(int userId, Connection connection, Path outputDir, List<PendingAction> planned, LocalDate today) {
        this(userId, connection, outputDir, planned, today, false);
    }

    private ToolContext(int userId, Connection connection, Path outputDir, List<PendingAction> planned, LocalDate today, boolean forAgent) {
        this.userId = userId;
        this.connection = connection;
        this.outputDir = outputDir;
        this.planned = planned;
        this.today = today;
        this.forAgent = forAgent;
    }

    public int userId() { return userId; }
    public Connection connection() { return connection; }
    public Path outputDir() { return outputDir; }
    public List<PendingAction> planned() { return planned; }
    public LocalDate today() { return today; }

    /** Konteks yang sama, tetapi ringkasannya untuk Claude. */
    ToolContext forAgent() { return new ToolContext(userId, connection, outputDir, planned, today, true); }

    /** Deadline di ringkasan aksi: "3 Jan 2027" untuk pengguna, YYYY-MM-DD untuk Claude. */
    public String date(LocalDateTime deadline) {
        return forAgent ? deadline.toLocalDate().toString() : DateText.deadline(deadline);
    }

    /** Dipanggil handler WRITE untuk menyimpan data yang dibutuhkan undo (misalnya deadline lama). */
    public void recordUndo(String key, Object value) { undoData.put(key, value); }
    public Map<String, Object> undoData() { return undoData; }
}
