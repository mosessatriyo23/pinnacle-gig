package com.rplbo.ukdw.todolistfix.agent.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rplbo.ukdw.todolistfix.agent.InputProblem;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.SimpleTool;
import com.rplbo.ukdw.todolistfix.agent.ToolContext;
import com.rplbo.ukdw.todolistfix.agent.ToolRegistry;
import com.rplbo.ukdw.todolistfix.util.DateText;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.date;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.deadline;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.integer;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.list;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.num;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.optInt;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.optNum;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.optStr;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.str;

/**
 * Semua tool agen Pinnacle Gig.
 * READ     : submit_plan, extract_brief, list_projects, list_tasks, check_capacity
 * WRITE    : create_project, create_task, reschedule_task
 * EXTERNAL : generate_quotation, draft_client_email
 * Sengaja tidak ada tool hapus: agen hanya boleh menambah dan menggeser.
 */
public final class PinnacleTools {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String NOT_DONE = "(t.progress IS NULL OR t.progress != 'Selesai')";

    private PinnacleTools() {}

    public static Path defaultOutputDir() {
        return Path.of(System.getProperty("user.home"), "PinnacleGig", "output");
    }

    public static ToolRegistry registry() {
        return new ToolRegistry()
                .register(submitPlan())
                .register(extractBrief())
                .register(listProjects())
                .register(listTasks())
                .register(checkCapacity())
                .register(createProject())
                .register(createTask())
                .register(rescheduleTask())
                .register(generateQuotation())
                .register(draftClientEmail());
    }

    // ===================== READ =====================

    static SimpleTool submitPlan() {
        return SimpleTool.read("submit_plan",
                        "Catat rencana langkah demi langkah sebelum mulai bekerja. Ditampilkan ke pengguna di Jejak agen.")
                .stringArray("steps", "Langkah-langkah rencana, singkat dan berurutan.", true)
                .handler((ctx, in) -> {
                    List<Object> steps = list(in, "steps");
                    if (steps.isEmpty()) throw new IllegalArgumentException("'steps' tidak boleh kosong.");
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < steps.size(); i++) sb.append(i + 1).append(". ").append(steps.get(i)).append('\n');
                    return sb.toString().trim();
                })
                .build();
    }

    static SimpleTool extractBrief() {
        return SimpleTool.read("extract_brief",
                        "Catat hasil pembacaan brief klien dalam bentuk terstruktur. Isi hanya yang disebut di brief.")
                .prop("client_name", "string", "Nama klien atau brand.", true)
                .prop("project_name", "string", "Nama proyek singkat, misalnya 'Branding Kopi Senja'.", true)
                .stringArray("scope", "Daftar deliverable yang disepakati.", true)
                .prop("fee", "number", "Total fee dalam Rupiah, bila disebut.", false)
                .prop("deadline", "string", "Deadline klien, YYYY-MM-DD, bila disebut.", false)
                .prop("revision_quota", "integer", "Jumlah revisi yang termasuk, bila disebut.", false)
                .prop("notes", "string", "Hal yang ambigu atau belum disebut klien.", false)
                .handler((ctx, in) -> {
                    Map<String, Object> brief = new LinkedHashMap<>();
                    brief.put("client_name", str(in, "client_name"));
                    brief.put("project_name", str(in, "project_name"));
                    brief.put("scope", list(in, "scope"));
                    brief.put("fee", optNum(in, "fee"));
                    brief.put("deadline", in.get("deadline") != null ? date(in, "deadline").toString() : null);
                    brief.put("revision_quota", optInt(in, "revision_quota"));
                    brief.put("notes", optStr(in, "notes"));
                    return JSON.writeValueAsString(brief);
                })
                .build();
    }

    static SimpleTool listProjects() {
        return SimpleTool.read("list_projects", "Daftar proyek (kategori) milik pengguna beserta klien, fee, dan kuota revisi.")
                .handler((ctx, in) -> {
                    String sql = "SELECT id, nama_kategori, client_name, fee, revisi_kuota, scope_json FROM kategori WHERE user_id = ?";
                    List<Map<String, Object>> rows = new ArrayList<>();
                    try (PreparedStatement ps = ctx.connection().prepareStatement(sql)) {
                        ps.setInt(1, ctx.userId());
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                Map<String, Object> r = new LinkedHashMap<>();
                                r.put("id", rs.getInt("id"));
                                r.put("name", rs.getString("nama_kategori"));
                                r.put("client_name", rs.getString("client_name"));
                                r.put("fee", rs.getObject("fee"));
                                r.put("revision_quota", rs.getObject("revisi_kuota"));
                                r.put("scope", rs.getString("scope_json"));
                                rows.add(r);
                            }
                        }
                    }
                    return JSON.writeValueAsString(rows);
                })
                .build();
    }

    static SimpleTool listTasks() {
        return SimpleTool.read("list_tasks",
                        "Daftar task yang belum selesai, bisa difilter rentang deadline dan nama proyek.")
                .prop("from", "string", "Deadline mulai, YYYY-MM-DD.", false)
                .prop("to", "string", "Deadline sampai, YYYY-MM-DD.", false)
                .prop("project_name", "string", "Filter nama proyek.", false)
                .handler((ctx, in) -> {
                    StringBuilder sql = new StringBuilder(
                            "SELECT t.id, t.judul, t.deadline, t.progress, t.prioritas, t.estimasi_jam, k.nama_kategori "
                                    + "FROM task t LEFT JOIN kategori k ON t.kategori_id = k.id "
                                    + "WHERE t.idUser = ? AND " + NOT_DONE);
                    List<Object> args = new ArrayList<>();
                    args.add(ctx.userId());
                    if (in.get("from") != null) { sql.append(" AND t.deadline >= ?"); args.add(date(in, "from").toString()); }
                    if (in.get("to") != null) { sql.append(" AND t.deadline <= ?"); args.add(date(in, "to") + "T23:59:59"); }
                    if (optStr(in, "project_name") != null) { sql.append(" AND k.nama_kategori = ?"); args.add(optStr(in, "project_name")); }
                    sql.append(" ORDER BY t.deadline");

                    List<Map<String, Object>> rows = new ArrayList<>();
                    try (PreparedStatement ps = ctx.connection().prepareStatement(sql.toString())) {
                        for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                Map<String, Object> r = new LinkedHashMap<>();
                                r.put("id", rs.getInt("id"));
                                r.put("title", rs.getString("judul"));
                                r.put("project", rs.getString("nama_kategori"));
                                r.put("deadline", rs.getString("deadline"));
                                r.put("estimated_hours", rs.getObject("estimasi_jam"));
                                r.put("priority", rs.getBoolean("prioritas"));
                                r.put("progress", rs.getString("progress"));
                                rows.add(r);
                            }
                        }
                    }
                    return JSON.writeValueAsString(rows);
                })
                .build();
    }

    static SimpleTool checkCapacity() {
        return SimpleTool.read("check_capacity",
                        "Hitung beban jam per minggu (Senin-Minggu) dari task yang belum selesai, dikelompokkan menurut "
                                + "minggu deadline-nya. Minggu di atas batas ditandai overload.")
                .prop("start_date", "string", "Awal rentang, YYYY-MM-DD.", true)
                .prop("end_date", "string", "Akhir rentang, YYYY-MM-DD (maksimal 12 minggu).", true)
                .prop("weekly_limit_hours", "number", "Batas jam kerja per minggu. Default 40.", false)
                .handler((ctx, in) -> {
                    LocalDate startWeek = date(in, "start_date").with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                    LocalDate end = date(in, "end_date");
                    if (end.isBefore(startWeek)) throw new IllegalArgumentException("end_date sebelum start_date.");
                    if (ChronoUnit.WEEKS.between(startWeek, end) > 12) throw new IllegalArgumentException("Rentang maksimal 12 minggu.");
                    double limit = optNum(in, "weekly_limit_hours") != null ? num(in, "weekly_limit_hours") : 40;

                    TreeMap<LocalDate, double[]> weeks = new TreeMap<>(); // [jam, jumlah task, task tanpa estimasi]
                    for (LocalDate w = startWeek; !w.isAfter(end); w = w.plusWeeks(1)) weeks.put(w, new double[3]);

                    String sql = "SELECT t.deadline, t.estimasi_jam FROM task t WHERE t.idUser = ? AND " + NOT_DONE
                            + " AND t.deadline >= ? AND t.deadline <= ?";
                    try (PreparedStatement ps = ctx.connection().prepareStatement(sql)) {
                        ps.setInt(1, ctx.userId());
                        ps.setString(2, startWeek.toString());
                        ps.setString(3, end + "T23:59:59");
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                LocalDate d = LocalDate.parse(rs.getString("deadline").substring(0, 10));
                                double[] w = weeks.get(d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
                                if (w == null) continue;
                                double h = rs.getDouble("estimasi_jam");
                                if (rs.wasNull()) w[2]++; else w[0] += h;
                                w[1]++;
                            }
                        }
                    }
                    List<Map<String, Object>> out = new ArrayList<>();
                    weeks.forEach((w, v) -> {
                        Map<String, Object> r = new LinkedHashMap<>();
                        r.put("week_start", w.toString());
                        r.put("week_end", w.plusDays(6).toString());
                        r.put("hours", v[0]);
                        r.put("limit", limit);
                        r.put("overload", v[0] > limit);
                        r.put("tasks", (int) v[1]);
                        r.put("tasks_without_estimate", (int) v[2]);
                        out.add(r);
                    });
                    return JSON.writeValueAsString(out);
                })
                .build();
    }

    // ===================== WRITE =====================

    static SimpleTool createProject() {
        return SimpleTool.write("create_project", "Buat proyek baru untuk satu klien.")
                .prop("name", "string", "Nama proyek, unik per pengguna.", true)
                .prop("client_name", "string", "Nama klien.", true)
                .prop("description", "string", "Deskripsi singkat.", false)
                .prop("fee", "number", "Fee proyek dalam Rupiah.", false)
                .prop("revision_quota", "integer", "Jumlah revisi yang termasuk fee.", false)
                .stringArray("scope", "Deliverable yang disepakati.", false)
                .summary((ctx, in) -> {
                    String name = str(in, "name");
                    if (findProjectId(ctx, name) != null) {
                        throw new InputProblem("Proyek '" + name + "' sudah ada. Pakai nama itu di create_task.",
                                "Proyek \"" + name + "\" sudah ada. Ganti namanya, atau hapus centang usulan ini.");
                    }
                    if (isProjectPlanned(ctx, name)) {
                        throw new InputProblem("Proyek '" + name + "' sudah diusulkan di rencana ini. Jangan diusulkan dua kali.",
                                "Proyek \"" + name + "\" sudah diusulkan di atas. Hapus centang salah satunya.");
                    }
                    Double fee = optNum(in, "fee");
                    return "Proyek baru \"" + name + "\" untuk " + str(in, "client_name")
                            + (fee != null ? ", fee " + rupiah(fee) : "")
                            + (optInt(in, "revision_quota") != null ? ", " + optInt(in, "revision_quota") + "x revisi" : "");
                })
                .handler((ctx, in) -> {
                    String name = str(in, "name");
                    if (findProjectId(ctx, name) != null) throw new IllegalStateException("Proyek '" + name + "' sudah ada.");
                    String sql = "INSERT INTO kategori (nama_kategori, deskripsi, user_id, client_name, fee, revisi_kuota, scope_json) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)";
                    try (PreparedStatement ps = ctx.connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, name);
                        ps.setString(2, optStr(in, "description"));
                        ps.setInt(3, ctx.userId());
                        ps.setString(4, str(in, "client_name"));
                        setNullableLong(ps, 5, optNum(in, "fee"));
                        setNullableLong(ps, 6, optNum(in, "revision_quota"));
                        ps.setString(7, JSON.writeValueAsString(list(in, "scope")));
                        ps.executeUpdate();
                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            if (!keys.next()) throw new SQLException("ID proyek tidak didapat.");
                            int id = keys.getInt(1);
                            ctx.recordUndo("kategori_id", id);
                            ctx.recordUndo("created", rowState(ctx, PROJECT_STATE, id));
                            return "Proyek dibuat";
                        }
                    }
                })
                .undo((ctx, undo) -> {
                    int id = ((Number) undo.get("kategori_id")).intValue();
                    try (PreparedStatement ps = ctx.connection().prepareStatement(
                            "SELECT COUNT(*) FROM task WHERE kategori_id = ? AND idUser = ?")) {
                        ps.setInt(1, id);
                        ps.setInt(2, ctx.userId());
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next() && rs.getInt(1) > 0) {
                                throw new IllegalStateException("Proyek masih berisi tugas. Batalkan tugasnya dulu.");
                            }
                        }
                    }
                    requireUnchanged(undo, rowState(ctx, PROJECT_STATE, id), "Proyek", "nama_kategori", "Proyek");
                    deleteOwned(ctx, "DELETE FROM kategori WHERE id = ? AND user_id = ?", id, "Proyek");
                    return "Pembuatan proyek dibatalkan";
                })
                .build();
    }

    static SimpleTool createTask() {
        return SimpleTool.write("create_task", "Buat satu task/sub-task dengan deadline dan estimasi jam.")
                .prop("title", "string", "Judul tugas yang konkret.", true)
                .prop("deadline", "string", "YYYY-MM-DD atau YYYY-MM-DDTHH:MM.", true)
                .prop("estimated_hours", "number", "Estimasi jam kerja.", true)
                .prop("project_name", "string", "Nama proyek (yang sudah ada atau yang diusulkan di rencana ini).", false)
                .prop("description", "string", "Detail tugas.", false)
                .prop("priority", "boolean", "Tandai prioritas.", false)
                .summary((ctx, in) -> {
                    LocalDateTime dl = deadline(in, "deadline");
                    double h = num(in, "estimated_hours");
                    if (h <= 0 || h > 200) throw new InputProblem("estimated_hours harus antara 0 dan 200.", "Estimasi jam harus lebih dari 0 dan paling banyak 200.");
                    String project = optStr(in, "project_name");
                    if (project != null && findProjectId(ctx, project) == null && !isProjectPlanned(ctx, project)) {
                        throw new InputProblem("Proyek '" + project + "' tidak ada. Pakai nama dari list_projects "
                                + "atau usulkan dulu dengan create_project.", "Proyek \"" + project + "\" belum ada. Centang usulan "
                                + "yang membuat proyek itu, ganti nama proyeknya, atau hapus centang tugas ini.");
                    }
                    return "Tugas \"" + str(in, "title") + "\"" + (project != null ? " di " + project : "")
                            + ", deadline " + ctx.date(dl) + ", " + fmtHours(h);
                })
                .handler((ctx, in) -> {
                    Integer projectId = null;
                    String project = optStr(in, "project_name");
                    if (project != null) {
                        projectId = findProjectId(ctx, project);
                        if (projectId == null) throw new IllegalStateException("Proyek '" + project + "' tidak ditemukan.");
                    }
                    String sql = "INSERT INTO task (judul, deskripsi, kategori_id, prioritas, idUser, deadline, progress, estimasi_jam) "
                            + "VALUES (?, ?, ?, ?, ?, ?, 'Belum Selesai', ?)";
                    try (PreparedStatement ps = ctx.connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, str(in, "title"));
                        ps.setString(2, optStr(in, "description"));
                        if (projectId != null) ps.setInt(3, projectId); else ps.setNull(3, Types.INTEGER);
                        ps.setBoolean(4, Boolean.TRUE.equals(in.get("priority")));
                        ps.setInt(5, ctx.userId());
                        ps.setString(6, deadline(in, "deadline").toString());
                        ps.setDouble(7, num(in, "estimated_hours"));
                        ps.executeUpdate();
                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            if (!keys.next()) throw new SQLException("ID task tidak didapat.");
                            int id = keys.getInt(1);
                            ctx.recordUndo("task_id", id);
                            ctx.recordUndo("created", rowState(ctx, TASK_STATE, id));
                            return "Tugas dibuat";
                        }
                    }
                })
                .undo((ctx, undo) -> {
                    int id = ((Number) undo.get("task_id")).intValue();
                    requireUnchanged(undo, rowState(ctx, TASK_STATE, id), "Tugas", "judul", "Semua Tugas");
                    deleteOwned(ctx, "DELETE FROM task WHERE id = ? AND idUser = ?", id, "Tugas");
                    return "Pembuatan tugas dibatalkan";
                })
                .build();
    }

    static SimpleTool rescheduleTask() {
        return SimpleTool.write("reschedule_task", "Geser deadline task yang sudah ada.")
                .prop("task_id", "integer", "ID task dari list_tasks.", true)
                .prop("new_deadline", "string", "Deadline baru, YYYY-MM-DD atau YYYY-MM-DDTHH:MM.", true)
                .prop("reason", "string", "Alasan singkat, ditampilkan ke pengguna.", true)
                .summary((ctx, in) -> {
                    int taskId = integer(in, "task_id");
                    String[] task = findTask(ctx, taskId);
                    for (PendingAction p : ctx.planned()) {
                        if (p.tool().name().equals("reschedule_task") && p.status() != PendingAction.Status.REJECTED
                                && Integer.valueOf(taskId).equals(optInt(p.input(), "task_id"))) {
                            throw new InputProblem("Task " + taskId + " sudah diusulkan untuk digeser (usulan #" + p.seq() + ").",
                                    "Tugas \"" + task[0] + "\" sudah digeser di usulan #" + p.seq() + ". Hapus centang salah satunya.");
                        }
                    }
                    String from = task[1] == null ? "tanpa deadline" : ctx.date(storedDeadline(task[1]));
                    return "Geser \"" + task[0] + "\" dari " + from + " ke " + ctx.date(deadline(in, "new_deadline"))
                            + ". Alasan: " + str(in, "reason").replaceAll("\\.+$", "");
                })
                .handler((ctx, in) -> {
                    int id = integer(in, "task_id");
                    String oldDeadline = findTask(ctx, id)[1]; // sekaligus memastikan task milik pengguna ini
                    String newDeadline = deadline(in, "new_deadline").toString();
                    updateDeadline(ctx, id, newDeadline);
                    ctx.recordUndo("task_id", id);
                    ctx.recordUndo("old_deadline", oldDeadline);
                    ctx.recordUndo("new_deadline", newDeadline);
                    return "Deadline digeser";
                })
                .undo((ctx, undo) -> {
                    int id = ((Number) undo.get("task_id")).intValue();
                    String[] task = findTask(ctx, id);
                    if (!String.valueOf(undo.get("new_deadline")).equals(task[1])) {
                        throw new IllegalStateException("Deadline \"" + task[0] + "\" sudah diubah lagi setelahnya, jadi tidak dibatalkan.");
                    }
                    updateDeadline(ctx, id, (String) undo.get("old_deadline"));
                    return "Deadline dikembalikan";
                })
                .build();
    }

    // ===================== EXTERNAL =====================

    static SimpleTool generateQuotation() {
        Map<String, Object> itemSchema = Map.of(
                "type", "object",
                "properties", Map.of(
                        "description", Map.of("type", "string"),
                        "amount", Map.of("type", "number", "description",
                                "Rupiah, lebih dari 0. Diskon langsung dikurangkan dari harga item.")),
                "required", List.of("description", "amount"));
        return SimpleTool.external("generate_quotation",
                        "Buat dokumen penawaran harga (HTML, bisa dicetak ke PDF) untuk klien. Berisi nominal uang.")
                .prop("client_name", "string", "Nama klien.", true)
                .prop("project_name", "string", "Nama proyek.", true)
                .schema("items", Map.of("type", "array", "items", itemSchema, "description", "Rincian biaya."), true)
                .prop("valid_until", "string", "Berlaku sampai, YYYY-MM-DD.", false)
                .prop("notes", "string", "Catatan, misalnya jumlah revisi dan termin pembayaran.", false)
                .summary((ctx, in) -> "Penawaran untuk " + str(in, "client_name") + " (" + str(in, "project_name")
                        + "), total " + rupiah(total(in)))
                .handler((ctx, in) -> {
                    StringBuilder rows = new StringBuilder();
                    for (Map<String, Object> item : items(in)) {
                        rows.append("<tr><td>").append(esc(String.valueOf(item.get("description"))))
                                .append("</td><td class=r>").append(rupiah(((Number) item.get("amount")).doubleValue()))
                                .append("</td></tr>");
                    }
                    String html = "<!DOCTYPE html><html lang=id><meta charset=utf-8><title>Penawaran</title>"
                            + "<style>body{font-family:sans-serif;max-width:720px;margin:40px auto}td{padding:6px;border-bottom:1px solid #ddd}.r{text-align:right}</style>"
                            + "<h1>Penawaran Harga</h1><p>Kepada: <b>" + esc(str(in, "client_name")) + "</b><br>Proyek: "
                            + esc(str(in, "project_name")) + "<br>Tanggal: " + DateText.date(LocalDate.now())
                            + (optStr(in, "valid_until") != null ? "<br>Berlaku sampai: " + DateText.date(date(in, "valid_until")) : "")
                            + "</p><table width=100%>" + rows + "<tr><td><b>Total</b></td><td class=r><b>" + rupiah(total(in))
                            + "</b></td></tr></table>"
                            + (optStr(in, "notes") != null ? "<p>" + esc(str(in, "notes")) + "</p>" : "") + "</html>";
                    Path file = writeOutput(ctx, "penawaran-" + slug(str(in, "client_name")) + ".html", html);
                    return "Penawaran disimpan: " + file;
                })
                .build();
    }

    static SimpleTool draftClientEmail() {
        return SimpleTool.external("draft_client_email",
                        "Siapkan draf email untuk klien. Email tidak dikirim otomatis; pengguna yang mengirimnya.")
                .prop("to_name", "string", "Nama penerima.", true)
                .prop("subject", "string", "Subjek email.", true)
                .prop("body", "string", "Isi email.", true)
                .summary((ctx, in) -> "Draf email ke " + str(in, "to_name") + ": \"" + str(in, "subject") + "\"")
                .handler((ctx, in) -> {
                    String text = "Kepada: " + str(in, "to_name") + "\nSubjek: " + str(in, "subject") + "\n\n" + str(in, "body") + "\n";
                    Path file = writeOutput(ctx, "email-" + slug(str(in, "to_name")) + ".txt", text);
                    return "Draf email disimpan: " + file;
                })
                .build();
    }

    // ===================== helper =====================

    private static Integer findProjectId(ToolContext ctx, String name) throws SQLException {
        try (PreparedStatement ps = ctx.connection().prepareStatement(
                "SELECT id FROM kategori WHERE user_id = ? AND nama_kategori = ?")) {
            ps.setInt(1, ctx.userId());
            ps.setString(2, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    /** Proyek yang diusulkan lewat create_project di rencana yang sama (yang tidak ditolak). */
    private static boolean isProjectPlanned(ToolContext ctx, String name) {
        for (PendingAction p : ctx.planned()) {
            if (p.tool().name().equals("create_project") && p.status() != PendingAction.Status.REJECTED
                    && name.equals(optStr(p.input(), "name"))) {
                return true;
            }
        }
        return false;
    }

    /** Data lama bisa berupa tanggal saja, atau memakai spasi di antara tanggal dan jam. */
    private static LocalDateTime storedDeadline(String text) {
        return text.length() > 10 ? LocalDateTime.parse(text.replace(' ', 'T')) : DateText.endOf(LocalDate.parse(text));
    }

    private static void updateDeadline(ToolContext ctx, int id, String deadline) throws SQLException {
        try (PreparedStatement ps = ctx.connection().prepareStatement(
                "UPDATE task SET deadline = ? WHERE id = ? AND idUser = ?")) {
            ps.setString(1, deadline);
            ps.setInt(2, id);
            ps.setInt(3, ctx.userId());
            if (ps.executeUpdate() != 1) throw new IllegalStateException("Tugas ini tidak bisa diubah.");
        }
    }

    private static void deleteOwned(ToolContext ctx, String sql, int id, String label) throws SQLException {
        try (PreparedStatement ps = ctx.connection().prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, ctx.userId());
            if (ps.executeUpdate() != 1) throw new IllegalStateException(label + " ini sudah tidak ada.");
        }
    }

    private static final String TASK_STATE =
            "SELECT judul, deskripsi, kategori_id, prioritas, deadline, progress, estimasi_jam FROM task WHERE id = ? AND idUser = ?";
    private static final String PROJECT_STATE =
            "SELECT nama_kategori, deskripsi, client_name, fee, revisi_kuota, scope_json FROM kategori WHERE id = ? AND user_id = ?";

    /** Isi baris saat ini sebagai teks, untuk mendeteksi perubahan oleh pengguna; null bila barisnya tidak ada. */
    private static Map<String, String> rowState(ToolContext ctx, String sql, int id) throws SQLException {
        try (PreparedStatement ps = ctx.connection().prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, ctx.userId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, String> state = new LinkedHashMap<>();
                for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                    String value = rs.getString(i);
                    state.put(rs.getMetaData().getColumnName(i), value == null ? "" : value);
                }
                return state;
            }
        }
    }

    /** Menolak undo bila pengguna sudah mengubah data buatan agen, supaya pekerjaannya tidak ikut terhapus. */
    private static void requireUnchanged(Map<String, Object> undo, Map<String, String> now, String label, String nameColumn, String page) {
        Object created = undo.get("created");
        // Log dari versi lama belum menyimpan kondisi awal, jadi tidak bisa dibandingkan.
        if (created == null || now == null || created.equals(now)) return;
        throw new IllegalStateException(label + " \"" + now.get(nameColumn) + "\" sudah diubah sejak dibuat agen, "
                + "jadi tidak dihapus. Hapus sendiri di halaman " + page + " bila tidak diperlukan.");
    }

    /** @return {judul, deadline}; error bila task tidak ada atau bukan milik pengguna. */
    private static String[] findTask(ToolContext ctx, int id) throws SQLException {
        try (PreparedStatement ps = ctx.connection().prepareStatement(
                "SELECT judul, deadline FROM task WHERE id = ? AND idUser = ?")) {
            ps.setInt(1, id);
            ps.setInt(2, ctx.userId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new InputProblem("Task id " + id + " tidak ditemukan.", "Tugas ini sudah tidak ada.");
                return new String[]{rs.getString(1), rs.getString(2)};
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> in) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object o : list(in, "items")) {
            if (!(o instanceof Map<?, ?> m) || !(m.get("amount") instanceof Number) || m.get("description") == null) {
                throw new InputProblem("Setiap item butuh 'description' dan 'amount' (angka).", "Setiap item butuh keterangan dan harga.");
            }
            String description = m.get("description").toString();
            if (description.isBlank()) throw new InputProblem("Setiap item butuh 'description'.", "Setiap item butuh keterangan.");
            double amount = ((Number) m.get("amount")).doubleValue();
            if (!(amount > 0) || Double.isInfinite(amount)) {
                throw new InputProblem("Nominal item '" + description + "' harus lebih dari 0.", "Harga \"" + description + "\" harus lebih dari 0.");
            }
            out.add((Map<String, Object>) m);
        }
        if (out.isEmpty()) throw new InputProblem("'items' tidak boleh kosong.", "Rincian harga tidak boleh kosong.");
        return out;
    }

    private static double total(Map<String, Object> in) {
        return items(in).stream().mapToDouble(i -> ((Number) i.get("amount")).doubleValue()).sum();
    }

    private static Path writeOutput(ToolContext ctx, String fileName, String content) throws Exception {
        Files.createDirectories(ctx.outputDir());
        String stamp = LocalDateTime.now().toString().replace(":", "").replace(".", "").substring(0, 15);
        int dot = fileName.lastIndexOf('.');
        for (int n = 1; ; n++) {
            String unique = n == 1 ? fileName : fileName.substring(0, dot) + "-" + n + fileName.substring(dot);
            Path file = ctx.outputDir().resolve(stamp + "-" + unique);
            try {
                // CREATE_NEW: dokumen yang sudah ada tidak pernah tertimpa.
                return Files.writeString(file, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            } catch (FileAlreadyExistsException e) {
                // coba nomor berikutnya
            }
        }
    }

    private static void setNullableLong(PreparedStatement ps, int idx, Double v) throws SQLException {
        if (v == null) ps.setNull(idx, Types.INTEGER); else ps.setLong(idx, Math.round(v));
    }

    public static String rupiah(double v) {
        NumberFormat f = NumberFormat.getNumberInstance(new Locale("id", "ID"));
        f.setMaximumFractionDigits(0);
        return "Rp" + f.format(v);
    }

    private static String fmtHours(double h) {
        return (h == Math.rint(h) ? String.valueOf((long) h) : String.valueOf(h)) + " jam";
    }

    private static String slug(String s) {
        String x = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return x.isEmpty() ? "klien" : x;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
