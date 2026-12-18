package com.rplbo.ukdw.todolistfix.util;

import org.mindrot.jbcrypt.BCrypt;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * PIN 6 digit milik pengguna, dipakai untuk menyetujui aksi EXTERNAL agen
 * (penawaran harga, draf email ke klien). Disimpan sebagai hash bcrypt.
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
    }

    public static boolean verify(int userId, String pin) throws SQLException {
        if (!isValidFormat(pin)) return false;
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT pin_hash FROM user_pin WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && BCrypt.checkpw(pin, rs.getString(1));
            }
        }
    }
}
