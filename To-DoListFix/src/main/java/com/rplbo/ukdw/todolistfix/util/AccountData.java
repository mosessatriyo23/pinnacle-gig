package com.rplbo.ukdw.todolistfix.util;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Data milik satu akun: diekspor ke JSON, atau dihapus permanen. */
public final class AccountData {

    /** Setiap tabel milik akun dan kolom pemiliknya, berurutan supaya yang menunjuk ke tabel lain dihapus lebih dulu. */
    static final Map<String, String> OWNER_COLUMNS = new LinkedHashMap<>();
    static {
        OWNER_COLUMNS.put("agent_log", "user_id");
        OWNER_COLUMNS.put("task", "idUser");
        OWNER_COLUMNS.put("kategori", "user_id");
        OWNER_COLUMNS.put("quotation_profile", "user_id");
        OWNER_COLUMNS.put("user_profile", "user_id");
        OWNER_COLUMNS.put("gmail_account", "user_id");
        OWNER_COLUMNS.put("user_pin", "user_id");
        OWNER_COLUMNS.put("remember_token", "user_id");
        OWNER_COLUMNS.put("auth_attempt", "user_id");
    }

    private AccountData() {}

    /** Menulis akun, profil (fotonya PNG dalam base64), profil penawaran, proyek, tugas, dan log aktivitas. Hash password, PIN, token masuk, dan izin Gmail tidak ikut. */
    public static void export(int userId, Path file) throws SQLException, IOException {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aplikasi", "Pinnacle Gig");
        data.put("diekspor_pada", LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString());
        try (Connection c = DatabaseUtil.getConnection()) {
            c.setAutoCommit(false); // semua tabel dibaca dari keadaan yang sama
            data.put("akun", rows(c, "SELECT id, username FROM users WHERE id = ?", userId).get(0));
            data.put("profil", single(c, "user_profile", userId));
            data.put("profil_penawaran", single(c, "quotation_profile", userId));
            data.put("gmail", rows(c, "SELECT email FROM gmail_account WHERE user_id = ?", userId).stream().findFirst().orElse(null));
            data.put("proyek", owned(c, "kategori", userId));
            data.put("tugas", owned(c, "task", userId));
            data.put("log_aktivitas", owned(c, "agent_log", userId));
        }
        Files.write(file, new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsBytes(data));
    }

    private static Map<String, Object> single(Connection c, String table, int userId) throws SQLException {
        return rows(c, "SELECT * FROM " + table + " WHERE user_id = ?", userId).stream().findFirst().orElse(null);
    }

    private static List<Map<String, Object>> owned(Connection c, String table, int userId) throws SQLException {
        return rows(c, "SELECT * FROM " + table + " WHERE " + OWNER_COLUMNS.get(table) + " = ? ORDER BY id", userId);
    }

    private static List<Map<String, Object>> rows(Connection c, String query, int userId) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(query)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) row.put(rs.getMetaData().getColumnName(i), rs.getObject(i));
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    /** Menghapus akun beserta semua datanya di database. Tidak bisa dibatalkan; bila gagal, tidak ada yang berubah. */
    public static void delete(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection()) {
            try (Statement st = c.createStatement()) {
                // Tanpa ini SQLite hanya menandai ruangnya kosong, dan isinya masih terbaca di file database.
                st.execute("PRAGMA secure_delete = ON");
            }
            c.setAutoCommit(false);
            try {
                for (Map.Entry<String, String> table : OWNER_COLUMNS.entrySet()) {
                    delete(c, table.getKey(), table.getValue(), userId);
                }
                if (delete(c, "users", "id", userId) != 1) throw new SQLException("Akun tidak ditemukan");
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    private static int delete(Connection c, String table, String ownerColumn, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + table + " WHERE " + ownerColumn + " = ?")) {
            ps.setInt(1, userId);
            return ps.executeUpdate();
        }
    }
}
