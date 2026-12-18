package com.rplbo.ukdw.todolistfix.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.prefs.Preferences;

/**
 * Identitas pengguna yang sedang login.
 *
 * <p>Identitas hanya disimpan di memori selama aplikasi berjalan. Pilihan "Ingat saya" menyimpan
 * token acak di Preferences pengguna dan hanya hash-nya di database, sehingga mengubah registry
 * (misalnya mengganti angka userId) tidak bisa dipakai untuk masuk sebagai akun lain.</p>
 */
public final class SessionHelper {

    static final int REMEMBER_DAYS = 30;
    private static final String PREF_NODE = "todoApp";
    private static final String LEGACY_USER_KEY = "userId";
    private static final String TOKEN_KEY = "rememberToken";
    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile int currentUserId = -1;

    private SessionHelper() {}

    /** Id pengguna yang sedang login, atau -1. */
    public static int getUserId() {
        return currentUserId;
    }

    public static int getCurrentUser() {
        return currentUserId;
    }

    /** Menandai pengguna sebagai login untuk sesi ini saja (tanpa mengingatnya). */
    public static void setCurrentUser(int userId) {
        currentUserId = userId;
    }

    /** Dipanggil setelah password benar. {@code remember} = kotak "Ingat saya" dicentang. */
    public static void login(int userId, boolean remember) {
        forgetRememberedLogin();
        currentUserId = userId;
        if (remember) rememberLogin(userId);
    }

    /** Logout: lupakan pengguna di memori dan token "Ingat saya" di perangkat ini. */
    public static void clearUserId() {
        currentUserId = -1;
        forgetRememberedLogin();
    }

    /**
     * Saat aplikasi dibuka: pulihkan pengguna dari token "Ingat saya" bila masih berlaku.
     * Mengembalikan id pengguna, atau -1 bila harus login.
     */
    public static int restoreRememberedUser() {
        Preferences prefs = prefs();
        prefs.remove(LEGACY_USER_KEY); // versi lama menyimpan userId mentah; tidak dipercaya lagi
        String token = prefs.get(TOKEN_KEY, null);
        if (token == null) return -1;
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT user_id FROM remember_token WHERE token_hash = ? AND expires_at > ?")) {
            ps.setString(1, hash(token));
            ps.setString(2, LocalDateTime.now().toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    currentUserId = rs.getInt(1);
                    return currentUserId;
                }
            }
        } catch (SQLException e) {
            System.err.println("Token login tidak bisa diperiksa: " + e.getMessage());
        }
        prefs.remove(TOKEN_KEY);
        return -1;
    }

    private static void rememberLogin(int userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO remember_token (token_hash, user_id, expires_at) VALUES (?, ?, ?)")) {
            ps.setString(1, hash(token));
            ps.setInt(2, userId);
            ps.setString(3, LocalDateTime.now().plusDays(REMEMBER_DAYS).toString());
            ps.executeUpdate();
            prefs().put(TOKEN_KEY, token);
        } catch (SQLException e) {
            System.err.println("Login tidak bisa diingat: " + e.getMessage());
        }
    }

    private static void forgetRememberedLogin() {
        Preferences prefs = prefs();
        String token = prefs.get(TOKEN_KEY, null);
        prefs.remove(TOKEN_KEY);
        prefs.remove(LEGACY_USER_KEY);
        if (token == null) return;
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM remember_token WHERE token_hash = ? OR expires_at <= ?")) {
            ps.setString(1, hash(token));
            ps.setString(2, LocalDateTime.now().toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Token login tidak bisa dihapus: " + e.getMessage());
        }
    }

    private static Preferences prefs() {
        // -Dpinnacle.prefs.node=... dipakai pengujian supaya tidak menyentuh login asli pengguna.
        return Preferences.userRoot().node(System.getProperty("pinnacle.prefs.node", PREF_NODE));
    }

    static String hash(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
