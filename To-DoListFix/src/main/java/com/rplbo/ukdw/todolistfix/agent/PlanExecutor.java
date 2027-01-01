package com.rplbo.ukdw.todolistfix.agent;

import com.rplbo.ukdw.todolistfix.agent.tools.ClientContact;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Menjalankan dan membatalkan aksi yang disetujui pengguna.
 * - Sebelum apa pun dijalankan, semua aksi yang disetujui divalidasi ulang (input bisa sudah diedit di
 *   Review Plan, dan aksi yang dirujuk bisa saja ditolak). Ada masalah => tidak ada yang dijalankan.
 * - Semua aksi WRITE dijalankan dalam SATU transaksi SQLite: satu gagal, semuanya dibatalkan. Kontak klien yang diketik
 *   di pesannya ({@link ClientContact}) disimpan di transaksi yang sama dan punya log serta Undo sendiri.
 * - Log aksi WRITE (termasuk data undo) ditulis di transaksi yang sama. Log gagal => perubahan ikut dibatalkan,
 *   jadi tidak pernah ada perubahan tanpa jejak dan tanpa Undo.
 * - Aksi EXTERNAL dijalankan setelah transaksi berhasil, dan hanya bila PIN sudah diverifikasi. Yang mengirim pesan
 *   ke klien dijalankan paling akhir, dan hanya bila semua dokumennya berhasil dibuat.
 */
public final class PlanExecutor {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String NOT_LOGGED = "\n(Aksi ini tidak tercatat di log aktivitas.)";

    private final AgentOrchestrator.ConnectionProvider db;
    private final Path outputDir;
    private final Function<String, AgentTool> toolLookup;
    private final Supplier<LocalDate> today;

    public PlanExecutor(AgentOrchestrator.ConnectionProvider db, Path outputDir, ToolRegistry registry) {
        this(db, outputDir, registry, LocalDate::now);
    }

    /** @param today tanggal hari ini, supaya pengujian dengan tanggal tetap tidak bergantung pada jam komputer */
    public PlanExecutor(AgentOrchestrator.ConnectionProvider db, Path outputDir, ToolRegistry registry, Supplier<LocalDate> today) {
        this.today = today;
        this.db = db;
        this.outputDir = outputDir;
        this.toolLookup = name -> ClientContact.SAVE.name().equals(name) ? ClientContact.SAVE : registry.get(name).orElse(null);
    }

    /** Folder tempat dokumen untuk klien disimpan. */
    public Path outputDir() { return outputDir; }

    /**
     * Validasi ulang aksi yang disetujui, berurutan, dan perbarui ringkasannya.
     * Bisa dipanggil UI setiap kali pengguna mengedit atau mencentang aksi.
     * @return daftar masalah; kosong bila rencana siap dijalankan.
     */
    public List<String> validate(List<PendingAction> actions, int userId) throws SQLException {
        try (Connection conn = db.get()) {
            return validate(conn, approved(actions), userId);
        }
    }

    private List<String> validate(Connection conn, List<PendingAction> approved, int userId) {
        List<String> problems = new ArrayList<>();
        List<PendingAction> before = new ArrayList<>();
        for (PendingAction a : approved) {
            Exception invalid = ToolInputs.validateReviewed(a.tool(), a.input());
            if (invalid == null) {
                try {
                    ToolContext ctx = new ToolContext(userId, conn, outputDir, List.copyOf(before), today.get());
                    a.setSummary(a.tool().summarize(ctx, a.input()));
                    a.tool().checkReady(ctx, a.input());
                } catch (Exception e) {
                    if (AgentText.problem(e) == null) AppLog.error("Usulan agen tidak bisa diperiksa", e);
                    invalid = e;
                }
            }
            if (invalid != null) problems.add("#" + a.seq() + " " + AgentText.tool(a.tool().name()) + ": " + explain(invalid));
            before.add(a);
        }
        return problems;
    }

    /** Nama proyek yang kontaknya ikut terisi bila pesan ini dijalankan bersama aksi lain yang disetujui, atau null. */
    public String contactProject(List<PendingAction> actions, PendingAction message, int userId) throws SQLException {
        try (Connection conn = db.get()) {
            return ClientContact.from(conn, userId, approved(actions), null).stream().filter(c -> c.seq() == message.seq())
                    .map(c -> ToolInputs.optStr(c.input(), "project_name")).findFirst().orElse(null);
        }
    }

    /** Menjalankan rencana agen; proyek untuk kontak kliennya dicari dari isi rencana. */
    public boolean execute(String runId, List<PendingAction> actions, int userId, boolean pinVerified)
            throws SQLException, PlanValidationException {
        return execute(runId, actions, userId, pinVerified, null);
    }

    /**
     * @param pinVerified true bila pengguna sudah memasukkan PIN yang benar di layar Review Plan.
     * @param projectId proyek asal pesannya, atau null bila dicari dari isi rencana; lihat {@link ClientContact#from}
     * @return true bila semua aksi yang disetujui berhasil.
     * @throws PlanValidationException bila ada aksi tidak valid; tidak ada yang dijalankan.
     */
    public boolean execute(String runId, List<PendingAction> actions, int userId, boolean pinVerified, Integer projectId)
            throws SQLException, PlanValidationException {
        List<PendingAction> approved = approved(actions);
        if (approved.stream().anyMatch(a -> a.risk().needsPin()) && !pinVerified) {
            throw new IllegalStateException("Masukkan PIN dulu sebelum menjalankan rencana ini.");
        }

        boolean allOk = true;
        try (Connection conn = db.get()) {
            List<String> problems = validate(conn, approved, userId);
            if (!problems.isEmpty()) throw new PlanValidationException(problems);

            // 1. WRITE: satu transaksi
            List<PendingAction> writes = new ArrayList<>(approved.stream().filter(a -> a.risk() == RiskLevel.WRITE).toList());
            writes.addAll(ClientContact.from(conn, userId, approved, projectId));
            if (!writes.isEmpty()) {
                conn.setAutoCommit(false);
                PendingAction current = null;
                try {
                    for (PendingAction a : writes) {
                        current = a;
                        ToolContext ctx = new ToolContext(userId, conn, outputDir, List.of(), today.get());
                        a.setResult(a.tool().execute(ctx, a.input()));
                        a.setUndoData(ctx.undoData());
                        a.setStatus(PendingAction.Status.EXECUTED);
                    }
                    current = null;
                    // Dua pesan ke klien yang sama bisa membawa kontak yang sama; yang kedua tidak mengubah apa pun.
                    writes.removeIf(a -> a.tool() == ClientContact.SAVE && a.undoData().isEmpty());
                    logWrites(conn, runId, userId, writes);
                    conn.commit();
                } catch (Exception e) {
                    conn.rollback();
                    AppLog.error("Perubahan dari rencana dibatalkan", e);
                    allOk = false;
                    String cause = explain(e);
                    String reason = current == null ? cause : "Dibatalkan karena aksi #" + current.seq() + " gagal: " + cause;
                    for (PendingAction a : writes) {
                        a.setStatus(PendingAction.Status.FAILED);
                        a.setResult(a == current ? cause : reason);
                        a.setUndoData(Map.of());
                    }
                } finally {
                    conn.setAutoCommit(true);
                }
            }

            // 2. EXTERNAL: hanya kalau semua WRITE berhasil. Pesan yang terkirim tidak bisa ditarik, jadi paling akhir.
            boolean dataSaved = allOk;
            boolean documentsSaved = true;
            List<PendingAction> externals = approved.stream().filter(a -> a.risk() == RiskLevel.EXTERNAL)
                    .sorted(Comparator.comparing(a -> a.tool().sends(a.input()))).toList();
            for (PendingAction a : externals) {
                boolean sends = a.tool().sends(a.input());
                if (!dataSaved || sends && !documentsSaved) {
                    a.setStatus(PendingAction.Status.FAILED);
                    a.setResult(dataSaved ? "Tidak dikirim karena dokumen di rencana ini gagal dibuat."
                            : "Tidak dijalankan karena perubahan data dibatalkan.");
                    continue;
                }
                try {
                    a.setResult(a.tool().execute(new ToolContext(userId, conn, outputDir, List.of(), today.get()), a.input()));
                    a.setStatus(PendingAction.Status.EXECUTED);
                } catch (Exception e) {
                    AppLog.error("Aksi " + a.tool().name() + " gagal", e);
                    allOk = false;
                    documentsSaved &= sends;
                    a.setStatus(PendingAction.Status.FAILED);
                    // Pesan IOException dari Java hanya berupa path, jadi jelaskan sendiri.
                    a.setResult(e instanceof IOException ? "Dokumen tidak bisa disimpan di " + outputDir
                            + ". Pastikan folder itu bisa ditulis dan penyimpanan tidak penuh." : explain(e));
                }
            }

            // 3. Log untuk sisanya: aksi EXTERNAL, yang ditolak, dan yang gagal. Perubahan data sudah tersimpan
            //    bersama log-nya, jadi kegagalan di sini tidak boleh membuat rencana terlihat gagal.
            for (PendingAction a : actions) {
                if (a.status() == PendingAction.Status.PROPOSED) a.reject();
                if (a.risk() == RiskLevel.WRITE && a.status() == PendingAction.Status.EXECUTED) continue;
                try {
                    log(conn, runId, userId, a);
                } catch (SQLException e) {
                    AppLog.error("Aksi " + a.tool().name() + " tidak tercatat di log aktivitas", e);
                    if (a.status() == PendingAction.Status.EXECUTED) {
                        a.setResult(a.result() + NOT_LOGGED);
                    }
                }
            }
        }
        return allOk;
    }

    private static void logWrites(Connection conn, String runId, int userId, List<PendingAction> writes) {
        try {
            for (PendingAction a : writes) log(conn, runId, userId, a);
        } catch (SQLException e) {
            throw new IllegalStateException("Log aktivitas tidak bisa ditulis, jadi tidak ada perubahan yang disimpan.", e);
        }
    }

    /**
     * Membatalkan semua aksi WRITE yang dieksekusi dalam satu run, urutan terbalik, dalam satu transaksi.
     * Aksi EXTERNAL (file yang sudah dibuat) tidak bisa dibatalkan dan dilewati.
     * @return jumlah aksi yang dibatalkan.
     */
    public int undoRun(String runId, int userId) throws SQLException {
        return undo("SELECT id, tool_name, undo_json FROM agent_log WHERE run_id = ? AND user_id = ? "
                + "AND status = 'EXECUTED' AND undo_json IS NOT NULL ORDER BY id DESC", runId, userId);
    }

    /** Membatalkan satu aksi dari Activity Log. */
    public int undoAction(int logId, int userId) throws SQLException {
        return undo("SELECT id, tool_name, undo_json FROM agent_log WHERE id = ? AND user_id = ? "
                + "AND status = 'EXECUTED' AND undo_json IS NOT NULL", logId, userId);
    }

    private int undo(String sql, Object key, int userId) throws SQLException {
        try (Connection conn = db.get()) {
            List<Object[]> rows = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, key);
                ps.setInt(2, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) rows.add(new Object[]{rs.getInt(1), rs.getString(2), rs.getString(3)});
                }
            }
            if (rows.isEmpty()) throw new IllegalStateException("Tidak ada aksi yang bisa dibatalkan.");

            conn.setAutoCommit(false);
            try {
                for (Object[] row : rows) {
                    AgentTool tool = toolLookup.apply((String) row[1]);
                    if (tool == null || !tool.undoable()) {
                        throw new IllegalStateException("Aksi \"" + AgentText.tool((String) row[1]) + "\" tidak bisa dibatalkan.");
                    }
                    Map<String, Object> data = JSON.readValue((String) row[2], new TypeReference<>() {});
                    String msg = tool.undo(new ToolContext(userId, conn, outputDir), data);
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE agent_log SET status = 'UNDONE', result = ? WHERE id = ?")) {
                        ps.setString(1, msg);
                        ps.setInt(2, (Integer) row[0]);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
                return rows.size();
            } catch (Exception e) {
                conn.rollback();
                throw e instanceof RuntimeException re ? re : new IllegalStateException("Data tidak bisa dikembalikan, jadi tidak ada yang berubah. Coba lagi.", e);
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    private static String explain(Exception e) {
        String reason = AgentText.problem(e);
        return reason != null ? reason : "Terjadi kesalahan di aplikasi. Coba lagi.";
    }

    private static List<PendingAction> approved(List<PendingAction> actions) {
        return actions.stream().filter(a -> a.status() == PendingAction.Status.APPROVED).toList();
    }

    private static void log(Connection conn, String runId, int userId, PendingAction a) throws SQLException {
        String sql = "INSERT INTO agent_log (run_id, user_id, tool_name, risk, input_json, summary, status, result, "
                + "undo_json, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, runId);
            ps.setInt(2, userId);
            ps.setString(3, a.tool().name());
            ps.setString(4, a.risk().name());
            ps.setString(5, toJson(a.input()));
            ps.setString(6, a.summary());
            ps.setString(7, a.status().name());
            ps.setString(8, a.result());
            ps.setString(9, a.undoData().isEmpty() ? null : toJson(a.undoData()));
            ps.setString(10, LocalDateTime.now().toString());
            ps.executeUpdate();
        }
    }

    private static String toJson(Object o) {
        try {
            return JSON.writeValueAsString(o);
        } catch (Exception e) {
            return String.valueOf(o);
        }
    }
}
