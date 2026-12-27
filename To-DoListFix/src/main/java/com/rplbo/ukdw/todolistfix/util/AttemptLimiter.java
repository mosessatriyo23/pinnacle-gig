package com.rplbo.ukdw.todolistfix.util;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;

/**
 * Membatasi tebakan password dan PIN. Setelah beberapa kali salah ada jeda yang makin lama. Hitungannya
 * disimpan di database, jadi membuka ulang halaman atau aplikasi tidak mengembalikannya ke nol.
 */
final class AttemptLimiter {

    static final AttemptLimiter PASSWORD = new AttemptLimiter("PASSWORD", 5, Duration.ofSeconds(30), Duration.ofMinutes(15));
    static final AttemptLimiter PIN = new AttemptLimiter("PIN", 3, Duration.ofMinutes(1), Duration.ofHours(1));

    private final String kind;
    private final int allowed;
    private final Duration firstWait;
    private final Duration longestWait;

    private AttemptLimiter(String kind, int allowed, Duration firstWait, Duration longestWait) {
        this.kind = kind;
        this.allowed = allowed;
        this.firstWait = firstWait;
        this.longestWait = longestWait;
    }

    /** Sisa waktu sampai boleh mencoba lagi; nol bila tidak terkunci. */
    Duration remaining(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT locked_until FROM auth_attempt WHERE user_id = ? AND kind = ?")) {
            ps.setInt(1, userId);
            ps.setString(2, kind);
            try (ResultSet rs = ps.executeQuery()) {
                String until = rs.next() ? rs.getString(1) : null;
                if (until == null) return Duration.ZERO;
                Duration left = Duration.between(Instant.now(), Instant.parse(until));
                // Lebih lama dari jeda terpanjang berarti jam komputer sempat salah saat kunci dibuat.
                return left.isNegative() || left.compareTo(longestWait) > 0 ? Duration.ZERO : left;
            }
        }
    }

    /** Percobaan yang masih boleh salah sebelum terkunci. */
    int left(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection()) {
            return Math.max(0, allowed - failed(c, userId));
        }
    }

    /** Mencatat satu percobaan salah; mulai batasnya, setiap kesalahan menggandakan jeda sebelumnya. */
    void fail(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO auth_attempt (user_id, kind, failed) VALUES (?, ?, 1) "
                    + "ON CONFLICT(user_id, kind) DO UPDATE SET failed = failed + 1")) {
                ps.setInt(1, userId);
                ps.setString(2, kind);
                ps.executeUpdate();
            }
            int over = failed(c, userId) - allowed;
            if (over < 0) return;
            Duration wait = firstWait.multipliedBy(1L << Math.min(over, 20));
            if (wait.compareTo(longestWait) > 0) wait = longestWait;
            try (PreparedStatement ps = c.prepareStatement("UPDATE auth_attempt SET locked_until = ? WHERE user_id = ? AND kind = ?")) {
                ps.setString(1, Instant.now().plus(wait).toString());
                ps.setInt(2, userId);
                ps.setString(3, kind);
                ps.executeUpdate();
            }
        }
    }

    void reset(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM auth_attempt WHERE user_id = ? AND kind = ?")) {
            ps.setInt(1, userId);
            ps.setString(2, kind);
            ps.executeUpdate();
        }
    }

    private int failed(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT failed FROM auth_attempt WHERE user_id = ? AND kind = ?")) {
            ps.setInt(1, userId);
            ps.setString(2, kind);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** "30 detik", "2 menit", atau "5 jam", dibulatkan ke atas. */
    static String text(Duration wait) {
        long seconds = Math.max(1, (wait.toMillis() + 999) / 1000);
        if (seconds < 60) return seconds + " detik";
        return seconds <= 3600 ? (seconds + 59) / 60 + " menit" : (seconds + 3599) / 3600 + " jam";
    }
}
