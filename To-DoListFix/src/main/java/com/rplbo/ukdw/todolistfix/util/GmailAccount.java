package com.rplbo.ukdw.todolistfix.util;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Akun Gmail yang dipakai satu pengguna untuk mengirim email. Selain alamatnya, semua isinya rahasia: hanya disimpan
 * di database komputer ini, dan jangan masuk ke log, pesan, atau ekspor.
 *
 * @param refreshToken izin dari Google untuk mengirim email atas nama akun ini
 */
public record GmailAccount(String email, String clientId, String clientSecret, String refreshToken) {

    /** @return null bila pengguna ini belum menghubungkan Gmail. */
    public static GmailAccount find(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection()) {
            return find(c, userId);
        }
    }

    public static GmailAccount find(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT email, client_id, client_secret, refresh_token FROM gmail_account WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new GmailAccount(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)) : null;
            }
        }
    }

    /** Menggantikan akun Gmail sebelumnya milik pengguna ini. */
    public void save(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT OR REPLACE INTO gmail_account (user_id, email, client_id, client_secret, refresh_token) VALUES (?, ?, ?, ?, ?)")) {
            ps.setInt(1, userId);
            ps.setString(2, email);
            ps.setString(3, clientId);
            ps.setString(4, clientSecret);
            ps.setString(5, refreshToken);
            ps.executeUpdate();
        }
    }

    public static void delete(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement();
             PreparedStatement ps = c.prepareStatement("DELETE FROM gmail_account WHERE user_id = ?")) {
            st.execute("PRAGMA secure_delete = ON"); // supaya izinnya tidak tersisa di file database
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    /** Tanpa rahasianya, supaya aman bila tidak sengaja tertulis di suatu tempat. */
    @Override
    public String toString() { return "GmailAccount[" + email + "]"; }
}
