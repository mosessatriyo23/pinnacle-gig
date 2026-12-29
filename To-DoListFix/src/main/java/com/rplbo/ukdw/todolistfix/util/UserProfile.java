package com.rplbo.ukdw.todolistfix.util;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Tampilan pengguna di aplikasi. Hanya disimpan di komputer ini: tidak dikirim ke AI dan tidak dipakai untuk masuk.
 *
 * @param username    untuk masuk; selalu ada
 * @param displayName boleh null
 * @param job         boleh null
 * @param photo       PNG persegi dari {@link ProfilePhoto}, boleh null
 */
public record UserProfile(String username, String displayName, String job, byte[] photo) {

    /** Nama yang ditampilkan: nama tampilan, atau username bila belum diisi. */
    public String name() { return displayName != null ? displayName : username; }

    /** @return profil akun ini, atau null bila akunnya tidak ada. */
    public static UserProfile find(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT u.username, p.display_name, p.job, p.photo "
                     + "FROM users u LEFT JOIN user_profile p ON p.user_id = u.id WHERE u.id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new UserProfile(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBytes(4)) : null;
            }
        }
    }

    /** @param displayName null untuk kembali memakai username; {@code job} null bila dikosongkan */
    public static void saveText(int userId, String displayName, String job) throws SQLException {
        save("INSERT INTO user_profile (user_id, display_name, job) VALUES (?, ?, ?) "
                + "ON CONFLICT(user_id) DO UPDATE SET display_name = excluded.display_name, job = excluded.job", userId, displayName, job);
    }

    /** @param photo null untuk menghapus fotonya */
    public static void savePhoto(int userId, byte[] photo) throws SQLException {
        save("INSERT INTO user_profile (user_id, photo) VALUES (?, ?) ON CONFLICT(user_id) DO UPDATE SET photo = excluded.photo", userId, photo);
    }

    private static void save(String statement, Object... values) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection(); PreparedStatement ps = c.prepareStatement(statement)) {
            for (int i = 0; i < values.length; i++) ps.setObject(i + 1, values[i]);
            ps.executeUpdate();
        }
    }
}
