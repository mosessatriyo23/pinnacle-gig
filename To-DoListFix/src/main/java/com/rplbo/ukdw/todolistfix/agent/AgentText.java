package com.rplbo.ukdw.todolistfix.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DateText;

import java.text.NumberFormat;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Pekerjaan agen dalam bahasa pengguna. Teks di sini tidak dikirim ke Claude. */
public final class AgentText {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_NAMES = 3;
    private static final int MAX_DETAIL = 1000;
    /** Tanggal di tengah kalimat. Tanggal di nama file tidak ikut, karena didahului garis miring atau diikuti teks lain. */
    private static final Pattern ISO_DATE = Pattern.compile(
            "(?<![\\w\\\\/.-])(\\d{4}-\\d{2}-\\d{2})(?:T(\\d{2}:\\d{2})(?::\\d{2})?)?(?![\\w-])");

    private static final Map<String, String> TOOLS = Map.ofEntries(
            Map.entry("extract_brief", "Membaca brief klien"),
            Map.entry("submit_plan", "Menyusun rencana"),
            Map.entry("list_projects", "Membaca daftar proyek"),
            Map.entry("list_tasks", "Membaca daftar tugas"),
            Map.entry("check_capacity", "Mengecek kapasitas mingguan"),
            Map.entry("create_project", "Buat proyek baru"),
            Map.entry("create_task", "Buat tugas"),
            Map.entry("reschedule_task", "Geser deadline tugas"),
            Map.entry("generate_quotation", "Buat penawaran harga"),
            Map.entry("draft_client_email", "Email ke klien"),
            Map.entry("save_client_contact", "Simpan kontak klien"));

    private static final Map<String, String> FIELDS = Map.ofEntries(
            Map.entry("title", "Judul tugas"), Map.entry("deadline", "Deadline"),
            Map.entry("estimated_hours", "Estimasi jam"), Map.entry("project_name", "Proyek"),
            Map.entry("description", "Deskripsi"), Map.entry("priority", "Prioritas"),
            Map.entry("name", "Nama proyek"), Map.entry("client_name", "Nama klien"),
            Map.entry("fee", "Fee (Rp)"), Map.entry("revision_quota", "Kuota revisi"),
            Map.entry("scope", "Daftar pekerjaan (satu per baris)"), Map.entry("task_id", "Tugas"),
            Map.entry("new_deadline", "Deadline baru"), Map.entry("reason", "Alasan"),
            Map.entry("valid_until", "Berlaku sampai"), Map.entry("payment_terms", "Termin pembayaran"),
            Map.entry("notes", "Catatan"),
            Map.entry("to_name", "Nama penerima"), Map.entry("to_email", "Email penerima"),
            Map.entry("to_whatsapp", "Nomor WhatsApp penerima"), Map.entry("subject", "Subjek"),
            Map.entry("body", "Isi pesan"), Map.entry("items", "Rincian harga"));

    private AgentText() {}

    public static String tool(String name) { return TOOLS.getOrDefault(name, "Langkah lain"); }

    public static String field(String key) { return FIELDS.getOrDefault(key, "Salah satu isian"); }

    /** Penyebab gagal yang boleh dibaca pengguna, atau null bila pesannya teknis (SQL, file) dan cukup ada di log. */
    public static String problem(Throwable e) {
        if (e instanceof InputProblem p) return p.userText();
        return e instanceof IllegalStateException ? e.getMessage() : null;
    }

    /** Satu kalimat dari hasil tool baca, yang aslinya berupa JSON untuk Claude. */
    static String result(String tool, String output) {
        try {
            JsonNode json = JSON.readTree(output);
            return switch (tool) {
                case "extract_brief" -> brief(json);
                case "list_projects" -> json.isEmpty() ? "Belum ada proyek." : json.size() + " proyek: " + names(json, "name") + ".";
                case "list_tasks" -> json.isEmpty() ? "Tidak ada tugas yang cocok."
                        : json.size() + " tugas belum selesai: " + names(json, "title") + ".";
                case "check_capacity" -> capacity(json);
                default -> "Selesai dibaca.";
            };
        } catch (JsonProcessingException | RuntimeException e) {
            return "Selesai dibaca.";
        }
    }

    private static String brief(JsonNode b) {
        List<String> parts = new ArrayList<>();
        parts.add("Klien " + b.path("client_name").asText() + ", proyek " + b.path("project_name").asText());
        if (b.hasNonNull("fee")) parts.add("fee " + PinnacleTools.rupiah(b.get("fee").asDouble()));
        if (b.hasNonNull("deadline")) parts.add("deadline " + readable(b.get("deadline").asText()));
        if (b.hasNonNull("revision_quota")) parts.add(b.get("revision_quota").asInt() + "x revisi");
        return String.join(", ", parts) + "." + (b.hasNonNull("notes") ? "\nCatatan: " + readable(b.get("notes").asText()) : "");
    }

    private static String names(JsonNode list, String key) {
        List<String> names = new ArrayList<>();
        for (JsonNode item : list) if (names.size() < MAX_NAMES) names.add(item.path(key).asText());
        int more = list.size() - names.size();
        return String.join(", ", names) + (more > 0 ? ", dan " + more + " lainnya" : "");
    }

    private static String capacity(JsonNode weeks) {
        List<String> full = new ArrayList<>();
        int withoutEstimate = 0;
        for (JsonNode w : weeks) {
            withoutEstimate += w.path("tasks_without_estimate").asInt();
            if (w.path("overload").asBoolean()) {
                full.add("minggu " + readable(w.path("week_start").asText()) + " (" + number(w.path("hours").asDouble())
                        + " dari " + number(w.path("limit").asDouble()) + " jam)");
            }
        }
        return (full.isEmpty() ? "Tidak ada minggu yang melebihi batas " + number(weeks.path(0).path("limit").asDouble()) + " jam."
                : "Melebihi batas: " + String.join(", ", full) + ".")
                + (withoutEstimate > 0 ? " " + withoutEstimate + " tugas belum punya estimasi jam." : "");
    }

    private static String number(double value) {
        NumberFormat f = NumberFormat.getNumberInstance(DateText.LOCALE);
        f.setMaximumFractionDigits(1);
        return f.format(value);
    }

    /** Isi asli langkah agen, untuk bagian "detail teknis" di jejak. */
    static String detail(String tool, Map<String, Object> input, String output) {
        String in;
        try {
            in = JSON.writeValueAsString(input);
        } catch (JsonProcessingException e) {
            in = String.valueOf(input);
        }
        String text = tool + "\nInput: " + in + "\nJawaban aplikasi: " + output;
        return text.length() > MAX_DETAIL ? text.substring(0, MAX_DETAIL) + "…" : text;
    }

    /**
     * Merapikan teks yang tidak ditulis aplikasi versi ini: tulisan Claude dan catatan log lama. Tanggal YYYY-MM-DD
     * menjadi "3 Jan 2027", sedangkan nomor ID dan kata "task" dari log lama dihilangkan.
     */
    public static String readable(String text) {
        if (text == null) return "";
        String t = text.replaceAll("^Task\\b", "Tugas").replaceAll("^Deadline task \\d+", "Deadline")
                .replaceAll("^(Proyek|Tugas) id \\d+", "$1").replaceAll(" \\(id \\d+\\)$", "");
        return ISO_DATE.matcher(t).replaceAll(m -> {
            try {
                LocalDate date = LocalDate.parse(m.group(1));
                return m.group(2) == null ? DateText.date(date) : DateText.deadline(LocalDateTime.parse(m.group(1) + "T" + m.group(2)));
            } catch (DateTimeException e) {
                return m.group();
            }
        });
    }
}
