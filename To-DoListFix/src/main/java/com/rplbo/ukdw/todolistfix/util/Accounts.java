package com.rplbo.ukdw.todolistfix.util;

import com.rplbo.ukdw.todolistfix.dao.UserDAO;
import com.rplbo.ukdw.todolistfix.dao.UserDAOManager;
import com.rplbo.ukdw.todolistfix.model.User;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;

/** Password akun: aturan untuk password baru, dan pemeriksaan dengan batas percobaan. */
public final class Accounts {

    public static final int MIN_PASSWORD = 8;
    /** bcrypt hanya membaca 72 byte pertama; sisanya tidak akan ikut diperiksa saat masuk. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private static final UserDAO USERS = new UserDAOManager();

    private Accounts() {}

    /**
     * Hanya untuk password baru. Akun lama dengan password yang lebih pendek tetap bisa masuk.
     *
     * @return pesan untuk pengguna, atau null bila password boleh dipakai.
     */
    public static String passwordProblem(String password) {
        if (password.codePointCount(0, password.length()) < MIN_PASSWORD) return "Password minimal " + MIN_PASSWORD + " karakter.";
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            return "Password terlalu panjang. Maksimal " + MAX_PASSWORD_BYTES + " karakter, atau lebih sedikit bila memakai emoji atau huruf khusus.";
        }
        return null;
    }

    /**
     * @param user akun yang password-nya cocok, atau null.
     * @param delay jeda sebelum boleh mencoba lagi; nol bila boleh langsung.
     */
    public record Check(User user, Duration delay) {
        /** Pesan untuk pengguna saat {@link #user} null. */
        public String problem(String wrong) {
            return delay.isZero() ? wrong : "Terlalu banyak percobaan yang salah. Coba lagi dalam " + AttemptLimiter.text(delay) + ".";
        }
    }

    /** Memeriksa username dan password. Sengaja lambat (bcrypt), jadi jangan dipanggil di thread layar. */
    public static Check signIn(String username, String password) throws SQLException {
        return check(USERS.findByName(username), password);
    }

    /** Memastikan yang memakai aplikasi adalah pemilik akun, misalnya sebelum mengganti PIN. */
    public static Check confirm(int userId, String password) throws SQLException {
        return check(USERS.findById(userId).stream().toList(), password);
    }

    private static Check check(List<User> accounts, String password) throws SQLException {
        for (User user : accounts) {
            if (AttemptLimiter.PASSWORD.remaining(user.getId()).isZero()) {
                if (BCrypt.checkpw(password, user.getPassword())) {
                    AttemptLimiter.PASSWORD.reset(user.getId());
                    return new Check(user, Duration.ZERO);
                }
            }
        }
        Duration wait = Duration.ZERO;
        for (User user : accounts) {
            if (AttemptLimiter.PASSWORD.remaining(user.getId()).isZero()) AttemptLimiter.PASSWORD.fail(user.getId());
            Duration left = AttemptLimiter.PASSWORD.remaining(user.getId());
            if (left.compareTo(wait) > 0) wait = left;
        }
        return new Check(null, wait);
    }
}
