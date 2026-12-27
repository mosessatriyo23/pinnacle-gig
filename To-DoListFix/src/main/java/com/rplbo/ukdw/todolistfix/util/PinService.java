package com.rplbo.ukdw.todolistfix.util;

import org.mindrot.jbcrypt.BCrypt;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;

/**
 * PIN 6 digit milik pengguna, dipakai untuk menyetujui aksi EXTERNAL agen
 * (penawaran harga, draf email ke klien). Disimpan sebagai hash bcrypt. Setelah tiga kali salah PIN terkunci
 * sementara; kuncinya tersimpan di database.
 */
public final class PinService {

    public static final int LENGTH = 6;

    private PinService() {}

    public static boolean isValidFormat(String pin) {
        return pin != null && pin.matches("\\d{" + LENGTH + "}");
    }

    public static boolean hasPin(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM user_pin WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public static void setPin(int userId, String pin) throws SQLException {
        if (!isValidFormat(pin)) throw new IllegalArgumentException("PIN harus " + LENGTH + " digit angka.");
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO user_pin(user_id, pin_hash) VALUES(?, ?) "
                             + "ON CONFLICT(user_id) DO UPDATE SET pin_hash = excluded.pin_hash")) {
            ps.setInt(1, userId);
            ps.setString(2, BCrypt.hashpw(pin, BCrypt.gensalt()));
            ps.executeUpdate();
        }
        AttemptLimiter.PIN.reset(userId);
    }

    /** Sisa waktu PIN terkunci; nol bila boleh dicoba. */
    public static Duration lockedFor(int userId) throws SQLException {
        return AttemptLimiter.PIN.remaining(userId);
    }

    static int attemptsLeft(int userId) throws SQLException {
        return AttemptLimiter.PIN.left(userId);
    }

    /** Penjelasan setelah PIN ditolak: terkunci berapa lama, atau sisa percobaannya. */
    public static String rejection(int userId) throws SQLException {
        Duration locked = lockedFor(userId);
        if (!locked.isZero()) {
            return "PIN terkunci karena terlalu sering salah. Coba lagi dalam " + AttemptLimiter.text(locked) + ", atau pilih Lupa PIN.";
        }
        int left = attemptsLeft(userId);
        return "PIN salah." + (left > 0 ? " Sisa percobaan: " + left + "." : "");
    }

    /** Selalu false selama PIN terkunci. Setiap PIN yang salah dihitung. */
    public static boolean verify(int userId, String pin) throws SQLException {
        if (!isValidFormat(pin) || !lockedFor(userId).isZero() || !hasPin(userId)) return false;
        boolean matches = matches(userId, pin);
        if (matches) AttemptLimiter.PIN.reset(userId); else AttemptLimiter.PIN.fail(userId);
        return matches;
    }

    private static boolean matches(int userId, String pin) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT pin_hash FROM user_pin WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && BCrypt.checkpw(pin, rs.getString(1));
            }
        }
    }
}
