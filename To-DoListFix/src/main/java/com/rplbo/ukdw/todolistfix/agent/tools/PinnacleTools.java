package com.rplbo.ukdw.todolistfix.agent.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rplbo.ukdw.todolistfix.agent.InputProblem;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.SimpleTool;
import com.rplbo.ukdw.todolistfix.agent.ToolContext;
import com.rplbo.ukdw.todolistfix.agent.ToolRegistry;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.util.Gmail;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;
import com.rplbo.ukdw.todolistfix.util.WhatsApp;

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
import java.util.HashMap;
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
                                + "minggu deadline-nya. Usulan create_task dan reschedule_task di rencana ini sudah ikut "
                                + "dihitung. Minggu di atas batas ditandai overload.")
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

                    Map<Integer, LocalDate> moved = new HashMap<>();
                    for (PendingAction p : ctx.planned()) {
                        if (p.status() == PendingAction.Status.REJECTED) continue;
                        if (p.tool().name().equals("reschedule_task")) {
                            moved.put(integer(p.input(), "task_id"), deadline(p.input(), "new_deadline").toLocalDate());
                        } else if (p.tool().name().equals("create_task")) {
                            addLoad(weeks, deadline(p.input(), "deadline").toLocalDate(), num(p.input(), "estimated_hours"));
                        }
                    }
                    String sql = "SELECT t.id, t.deadline, t.estimasi_jam FROM task t WHERE t.idUser = ? AND " + NOT_DONE;
                    try (PreparedStatement ps = ctx.connection().prepareStatement(sql)) {
                        ps.setInt(1, ctx.userId());
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                LocalDate d = moved.get(rs.getInt("id"));
                                String saved = rs.getString("deadline");
                                if (d == null && saved != null && !saved.isBlank()) d = storedDeadline(saved).toLocalDate();
                                double h = rs.getDouble("estimasi_jam");
                                if (d != null) addLoad(weeks, d, rs.wasNull() ? null : h);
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
                    Project saved = findProject(ctx, name);
                    if (saved != null) {
                        throw new InputProblem("Proyek '" + saved.name() + "' sudah ada. Pakai nama itu di create_task.",
                                "Proyek \"" + saved.name() + "\" sudah ada. Ganti namanya, atau hapus centang usulan ini.");
                    }
                    String planned = plannedProject(ctx, name);
                    if (planned != null) {
                        throw new InputProblem("Proyek '" + planned + "' sudah diusulkan di rencana ini. Jangan diusulkan dua kali.",
                                "Proyek \"" + planned + "\" sudah diusulkan di atas. Hapus centang salah satunya.");
                    }
                    Double fee = optNum(in, "fee");
                    if (fee != null && fee < 0) {
                        throw new InputProblem("'fee' tidak boleh negatif. Kosongkan bila tidak disebut di brief.", "Fee tidak boleh kurang dari 0.");
                    }
                    if (optInt(in, "revision_quota") != null && optInt(in, "revision_quota") < 0) {
                        throw new InputProblem("'revision_quota' tidak boleh negatif. Kosongkan bila tidak disebut di brief.", "Kuota revisi tidak boleh kurang dari 0.");
                    }
                    return "Proyek baru \"" + name + "\" untuk " + str(in, "client_name")
                            + (fee != null ? ", fee " + rupiah(fee) : "")
                            + (optInt(in, "revision_quota") != null ? ", " + optInt(in, "revision_quota") + "x revisi" : "");
                })
                .handler((ctx, in) -> {
                    String name = str(in, "name");
                    if (findProject(ctx, name) != null) throw new IllegalStateException("Proyek '" + name + "' sudah ada.");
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
                    requireNotPast(ctx, dl);
                    String typed = optStr(in, "project_name");
                    Project saved = typed == null ? null : findProject(ctx, typed);
                    String project = saved != null ? saved.name() : typed == null ? null : plannedProject(ctx, typed);
                    if (typed != null && project == null) {
                        throw new InputProblem("Proyek '" + typed + "' tidak ada. Pakai nama dari list_projects "
                                + "atau usulkan dulu dengan create_project.", "Proyek \"" + typed + "\" belum ada. Centang usulan "
                                + "yang membuat proyek itu, ganti nama proyeknya, atau hapus centang tugas ini.");
                    }
                    return "Tugas \"" + str(in, "title") + "\"" + (project != null ? " di " + project : "")
                            + ", deadline " + ctx.date(dl) + ", " + fmtHours(h);
                })
                .handler((ctx, in) -> {
                    Project project = null;
                    if (optStr(in, "project_name") != null) {
                        project = findProject(ctx, optStr(in, "project_name"));
                        if (project == null) throw new IllegalStateException("Proyek '" + optStr(in, "project_name") + "' tidak ditemukan.");
                    }
                    String sql = "INSERT INTO task (judul, deskripsi, kategori_id, prioritas, idUser, deadline, progress, estimasi_jam) "
                            + "VALUES (?, ?, ?, ?, ?, ?, 'Belum Selesai', ?)";
                    try (PreparedStatement ps = ctx.connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, str(in, "title"));
                        ps.setString(2, optStr(in, "description"));
                        if (project != null) ps.setInt(3, project.id()); else ps.setNull(3, Types.INTEGER);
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
                    if ("Selesai".equals(task[2])) {
                        throw new InputProblem("Task " + taskId + " sudah selesai, jadi deadline-nya tidak perlu digeser.",
                                "Tugas \"" + task[0] + "\" sudah selesai, jadi tidak perlu digeser. Hapus centang usulan ini.");
                    }
                    for (PendingAction p : ctx.planned()) {
                        if (p.tool().name().equals("reschedule_task") && p.status() != PendingAction.Status.REJECTED
                                && Integer.valueOf(taskId).equals(optInt(p.input(), "task_id"))) {
                            throw new InputProblem("Task " + taskId + " sudah diusulkan untuk digeser (usulan #" + p.seq() + ").",
                                    "Tugas \"" + task[0] + "\" sudah digeser di usulan #" + p.seq() + ". Hapus centang salah satunya.");
                        }
                    }
                    requireNotPast(ctx, deadline(in, "new_deadline"));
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
        Map<String, Object> itemSchema = SimpleTool.ordered(
                "type", "object",
                "properties", SimpleTool.ordered(
                        "description", Map.of("type", "string"),
                        "amount", SimpleTool.ordered("type", "number", "description",
                                "Rupiah, lebih dari 0. Diskon langsung dikurangkan dari harga item.")),
                "required", List.of("description", "amount"),
                "additionalProperties", false);
        return SimpleTool.external("generate_quotation",
                        "Buat dokumen penawaran harga (HTML, bisa dicetak ke PDF) untuk klien. Berisi nominal uang.")
                .prop("client_name", "string", "Nama klien.", true)
                .prop("project_name", "string", "Nama proyek.", true)
                .schema("items", SimpleTool.ordered("type", "array", "items", itemSchema, "description", "Rincian biaya."), true)
                .prop("valid_until", "string", "Berlaku sampai, YYYY-MM-DD. Kosongkan bila tidak disebut; aplikasi memakai masa berlaku dari profil pengguna.", false)
                .prop("payment_terms", "string", "Termin pembayaran yang disebut di brief. Kosongkan bila tidak disebut; aplikasi memakai termin dari profil pengguna.", false)
                .prop("notes", "string", "Catatan untuk klien, misalnya jumlah revisi. Jangan menulis pajak, identitas, atau rekening pengguna: aplikasi yang mengisinya.", false)
                .summary((ctx, in) -> quotation(ctx, in).summary())
                .ready((ctx, in) -> requireProfile(quotation(ctx, in)))
                .handler((ctx, in) -> {
                    Quotation quotation = requireProfile(quotation(ctx, in));
                    String number = QuotationProfile.nextNumber(ctx.connection(), ctx.userId(), quotation.date());
                    Path file = writeOutput(ctx, "penawaran-" + slug(quotation.client()) + ".html", quotation.html(number));
                    return "Penawaran " + number + " disimpan: " + file;
                })
                .build();
    }

    private static Quotation quotation(ToolContext ctx, Map<String, Object> in) throws SQLException {
        Quotation quotation = Quotation.of(in, QuotationProfile.find(ctx.connection(), ctx.userId()), ctx.today());
        if (optStr(in, "valid_until") != null && quotation.validUntil().isBefore(ctx.today())) {
            throw new InputProblem("'valid_until' " + quotation.validUntil() + " sudah lewat; hari ini " + ctx.today()
                    + ". Kosongkan bila tidak disebut di brief.", "Masa berlaku penawaran (" + DateText.date(quotation.validUntil())
                    + ") sudah lewat. Pilih hari ini atau setelahnya, atau kosongkan.");
        }
        return quotation;
    }

    private static Quotation requireProfile(Quotation quotation) {
        if (quotation.profile() == null) throw new IllegalStateException("Isi profil penawaran dulu, supaya nama dan kontakmu tercantum di dokumennya.");
        return quotation;
    }

    static SimpleTool draftClientEmail() {
        return SimpleTool.external("draft_client_email",
                        "Siapkan draf email untuk klien. Email tidak dikirim otomatis; pengguna yang mengirimnya.")
                .prop("to_name", "string", "Nama penerima.", true)
                .prop("subject", "string", "Subjek email.", true)
                .prop("body", "string", "Isi email.", true)
                .userProp("to_email", "Kosong = disimpan sebagai draf")
                .userProp("to_whatsapp", "Misalnya 0812-3456-7890")
                .sends(in -> optStr(in, "to_email") != null)
                .summary((ctx, in) -> {
                    String email = email(in);
                    whatsApp(in);
                    return (email == null ? "Draf email ke " + str(in, "to_name") : "Kirim email ke " + str(in, "to_name") + " (" + email + ")")
                            + ": \"" + str(in, "subject") + "\"";
                })
                .ready((ctx, in) -> {
                    if (email(in) != null) gmail(ctx);
                })
                .handler((ctx, in) -> {
                    String email = email(in);
                    String text = "Kepada: " + str(in, "to_name") + (email == null ? "" : " <" + email + ">")
                            + "\nSubjek: " + str(in, "subject") + "\n\n" + str(in, "body") + "\n";
                    Path file = writeOutput(ctx, "email-" + slug(str(in, "to_name")) + ".txt", text);
                    if (email == null) return "Email belum terkirim, baru disimpan sebagai draf: " + file;
                    GmailAccount sender = gmail(ctx);
                    try {
                        Gmail.send(sender, email, str(in, "subject"), str(in, "body"));
                    } catch (IllegalStateException e) {
                        throw new IllegalStateException(e.getMessage() + " Isinya tersimpan sebagai draf di folder " + ctx.outputDir() + ".", e);
                    }
                    return "Email terkirim ke " + email + " dari " + sender.email() + ". Salinannya: " + file;
                })
                .build();
    }

    private static GmailAccount gmail(ToolContext ctx) throws SQLException {
        GmailAccount account = GmailAccount.find(ctx.connection(), ctx.userId());
        if (account == null) {
            throw new IllegalStateException("Gmail belum terhubung. Hubungkan di Pengaturan, tab Email, "
                    + "atau kosongkan email penerima supaya pesannya disimpan sebagai draf.");
        }
        return account;
    }

    /** Alamat tujuan yang diisi pengguna, atau null bila pesannya hanya disimpan. */
    private static String email(Map<String, Object> in) {
        String address = optStr(in, "to_email");
        if (address == null || Gmail.isAddress(address)) return address;
        String problem = "Email penerima tidak sah. Isi satu alamat, misalnya nama@contoh.com.";
        throw new InputProblem(problem, problem);
    }

    /** Nomor WhatsApp yang diisi pengguna, dalam format internasional, atau null. */
    public static String whatsApp(Map<String, Object> in) {
        String typed = optStr(in, "to_whatsapp");
        if (typed == null) return null;
        String number = WhatsApp.number(typed);
        String problem = "Nomor WhatsApp penerima tidak sah. Contohnya 0812-3456-7890.";
        if (number == null) throw new InputProblem(problem, problem);
        return number;
    }

    // ===================== helper =====================

    private record Project(int id, String name) {}

    /** Proyek dengan nama ini, atau null. Nama yang sama persis didahulukan, lalu yang hanya beda huruf besar atau spasi. */
    private static Project findProject(ToolContext ctx, String name) throws SQLException {
        Project similar = null;
        try (PreparedStatement ps = ctx.connection().prepareStatement("SELECT id, nama_kategori FROM kategori WHERE user_id = ? ORDER BY id")) {
            ps.setInt(1, ctx.userId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Project project = new Project(rs.getInt(1), rs.getString(2));
                    if (name.equals(project.name())) return project;
                    if (similar == null && sameName(name, project.name())) similar = project;
                }
            }
        }
        return similar;
    }

    /** Nama proyek ini di create_project yang tidak ditolak di rencana yang sama, atau null. */
    private static String plannedProject(ToolContext ctx, String name) {
        for (PendingAction p : ctx.planned()) {
            String planned = optStr(p.input(), "name");
            if (p.tool().name().equals("create_project") && p.status() != PendingAction.Status.REJECTED && sameName(name, planned)) return planned;
        }
        return null;
    }

    private static boolean sameName(String a, String b) {
        return b != null && a.strip().replaceAll("\\s+", " ").equalsIgnoreCase(b.strip().replaceAll("\\s+", " "));
    }

    private static void requireNotPast(ToolContext ctx, LocalDateTime deadline) {
        LocalDate day = deadline.toLocalDate();
        if (!day.isBefore(ctx.today())) return;
        throw new InputProblem("Deadline " + day + " sudah lewat; hari ini " + ctx.today() + ". Pakai hari ini atau setelahnya.",
                "Deadline " + DateText.date(day) + " sudah lewat. Pilih hari ini atau setelahnya.");
    }

    /** Menambah satu tugas ke minggu deadline-nya; di luar rentang diabaikan. {@code hours} null berarti tanpa estimasi. */
    private static void addLoad(Map<LocalDate, double[]> weeks, LocalDate deadline, Double hours) {
        double[] week = weeks.get(deadline.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
        if (week == null) return;
        if (hours == null) week[2]++; else week[0] += hours;
        week[1]++;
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
            "SELECT nama_kategori, deskripsi, client_name, fee, revisi_kuota, scope_json, "
                    + "status, revisi_terpakai, client_email, client_whatsapp FROM kategori WHERE id = ? AND user_id = ?";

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
        if (!(created instanceof Map<?, ?> before) || now == null) return;
        // Kolom yang belum ada saat log ditulis dan masih kosong bukan perubahan oleh pengguna.
        now.entrySet().removeIf(e -> e.getValue().isEmpty() && !before.containsKey(e.getKey()));
        if (before.equals(now)) return;
        throw new IllegalStateException(label + " \"" + now.get(nameColumn) + "\" sudah diubah sejak dibuat agen, "
                + "jadi tidak dihapus. Hapus sendiri di halaman " + page + " bila tidak diperlukan.");
    }

    /** @return {judul, deadline, progress}; error bila task tidak ada atau bukan milik pengguna. */
    private static String[] findTask(ToolContext ctx, int id) throws SQLException {
        try (PreparedStatement ps = ctx.connection().prepareStatement(
                "SELECT judul, deadline, progress FROM task WHERE id = ? AND idUser = ?")) {
            ps.setInt(1, id);
            ps.setInt(2, ctx.userId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new InputProblem("Task id " + id + " tidak ditemukan.", "Tugas ini sudah tidak ada.");
                return new String[]{rs.getString(1), rs.getString(2), rs.getString(3)};
            }
        }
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
}
