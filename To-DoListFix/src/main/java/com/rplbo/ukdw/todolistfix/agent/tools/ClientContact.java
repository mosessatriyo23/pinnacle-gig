package com.rplbo.ukdw.todolistfix.agent.tools;

import com.rplbo.ukdw.todolistfix.agent.AgentTool;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.SimpleTool;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.optInt;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.optStr;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.str;

/**
 * Email dan nomor WhatsApp yang diketik pengguna di pesan untuk klien ikut mengisi kontak proyeknya, supaya tidak perlu
 * diketik lagi. Hanya kolom yang masih kosong yang diisi, dan hanya bila proyeknya pasti: kontak di proyek yang salah
 * bisa membuat pesan berikutnya sampai ke orang lain.
 */
public final class ClientContact {

    /** Dijalankan aplikasi, bukan agen: tidak ada di {@link PinnacleTools#registry()}, jadi Claude tidak mengetahuinya. */
    public static final AgentTool SAVE = SimpleTool.write("save_client_contact", "Mengisi kontak klien di proyek.")
            .prop("project_name", "string", "Nama proyek.", true)
            .prop("project_id", "integer", "ID proyek yang sudah ada.", false)
            .userProp("to_email", "Email klien")
            .userProp("to_whatsapp", "Nomor WhatsApp klien")
            .handler((ctx, in) -> {
                List<Project> projects = saved(ctx.connection(), ctx.userId());
                Integer id = optInt(in, "project_id");
                Project project = id != null ? byId(projects, id) : byName(projects, str(in, "project_name"));
                Map<String, String> missing = project == null ? Map.of() : missing(project, in);
                if (missing.isEmpty()) return "Kontaknya sudah terisi";
                try (PreparedStatement ps = ctx.connection().prepareStatement("UPDATE kategori SET client_email = COALESCE(?, client_email), "
                        + "client_whatsapp = COALESCE(?, client_whatsapp) WHERE id = ? AND user_id = ?")) {
                    ps.setString(1, missing.get("to_email"));
                    ps.setString(2, missing.get("to_whatsapp"));
                    ps.setInt(3, project.id());
                    ps.setInt(4, ctx.userId());
                    ps.executeUpdate();
                }
                ctx.recordUndo("kategori_id", project.id());
                missing.forEach(ctx::recordUndo);
                return "Kontak disimpan";
            })
            .undo((ctx, undo) -> {
                // Kontak yang sudah diganti pengguna setelah itu tidak ikut dikosongkan.
                try (PreparedStatement ps = ctx.connection().prepareStatement("UPDATE kategori SET client_email = NULLIF(client_email, ?), "
                        + "client_whatsapp = NULLIF(client_whatsapp, ?) WHERE id = ? AND user_id = ?")) {
                    ps.setString(1, (String) undo.get("to_email"));
                    ps.setString(2, (String) undo.get("to_whatsapp"));
                    ps.setInt(3, ((Number) undo.get("kategori_id")).intValue());
                    ps.setInt(4, ctx.userId());
                    ps.executeUpdate();
                }
                return "Kontak dikosongkan lagi";
            })
            .build();

    /** @param id null untuk proyek yang baru diusulkan di rencana yang sama */
    private record Project(Integer id, String name, String client, String email, String whatsApp) {}

    private ClientContact() {}

    /**
     * Kontak yang perlu disimpan bila aksi-aksi ini dijalankan, dengan nomor urut pesan asalnya.
     * @param projectId proyek semua pesan ini, atau null bila harus dicari dari isi rencananya
     */
    public static List<PendingAction> from(Connection conn, int userId, List<PendingAction> approved, Integer projectId) throws SQLException {
        List<PendingAction> messages = approved.stream().filter(a -> a.tool().userProperties().containsKey("to_email"))
                .filter(a -> optStr(a.input(), "to_email") != null || optStr(a.input(), "to_whatsapp") != null).toList();
        if (messages.isEmpty()) return List.of();

        List<Project> projects = saved(conn, userId);
        Set<Project> mentioned = new LinkedHashSet<>();
        for (PendingAction a : approved) {
            if (a.tool().name().equals("create_project")) {
                projects.add(new Project(null, optStr(a.input(), "name"), optStr(a.input(), "client_name"), null, null));
            }
        }
        for (PendingAction a : approved) {
            String name = optStr(a.input(), a.tool().name().equals("create_project") ? "name" : "project_name");
            if (name != null) mentioned.add(byName(projects, name));
        }
        mentioned.remove(null);

        List<PendingAction> contacts = new ArrayList<>();
        for (PendingAction message : messages) {
            String recipient = str(message.input(), "to_name");
            boolean onlyRecipient = messages.stream().allMatch(m -> PinnacleTools.sameName(recipient, optStr(m.input(), "to_name")));
            Project project = projectId != null ? byId(projects, projectId)
                    : mentioned.size() == 1 && onlyRecipient ? mentioned.iterator().next()
                    : only(projects.stream().filter(p -> PinnacleTools.sameName(recipient, p.client())).toList());
            Map<String, String> missing = project == null ? Map.of() : missing(project, message.input());
            if (missing.isEmpty()) continue;
            Map<String, Object> input = new LinkedHashMap<>(missing);
            input.put("project_name", project.name());
            if (project.id() != null) input.put("project_id", project.id());
            String what = missing.size() == 2 ? "Email dan WhatsApp" : missing.containsKey("to_email") ? "Email" : "WhatsApp";
            contacts.add(new PendingAction(message.seq(), SAVE, input, what + " klien di proyek \"" + project.name() + "\""));
        }
        return contacts;
    }

    /** Isian pesan yang belum ada di kontak proyek. */
    private static Map<String, String> missing(Project project, Map<String, Object> in) {
        Map<String, String> missing = new LinkedHashMap<>();
        if (project.email() == null && optStr(in, "to_email") != null) missing.put("to_email", optStr(in, "to_email"));
        if (project.whatsApp() == null && optStr(in, "to_whatsapp") != null) missing.put("to_whatsapp", optStr(in, "to_whatsapp"));
        return missing;
    }

    private static List<Project> saved(Connection conn, int userId) throws SQLException {
        List<Project> projects = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT id, nama_kategori, client_name, NULLIF(TRIM(client_email), ''), "
                + "NULLIF(TRIM(client_whatsapp), '') FROM kategori WHERE user_id = ? ORDER BY id")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) projects.add(new Project(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)));
            }
        }
        return projects;
    }

    private static Project byId(List<Project> projects, int id) {
        return only(projects.stream().filter(p -> p.id() != null && p.id() == id).toList());
    }

    /** Nama yang sama persis didahulukan; null bila tidak ada, atau ada lebih dari satu. */
    private static Project byName(List<Project> projects, String name) {
        List<Project> exact = projects.stream().filter(p -> Objects.equals(p.name(), name)).toList();
        return only(!exact.isEmpty() ? exact : projects.stream().filter(p -> PinnacleTools.sameName(name, p.name())).toList());
    }

    private static Project only(List<Project> found) { return found.size() == 1 ? found.get(0) : null; }
}
