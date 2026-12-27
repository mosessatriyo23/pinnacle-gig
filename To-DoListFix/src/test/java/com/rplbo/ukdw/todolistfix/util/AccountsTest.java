package com.rplbo.ukdw.todolistfix.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** F-15 dan F-16: aturan password baru, jeda setelah salah berulang, dan kunci PIN yang bertahan. */
class AccountsTest {

    private static final int RINA = 1, SARI_LAMA = 2, SARI = 3;

    @TempDir
    Path tmp;

    @BeforeEach
    void setUp() throws Exception {
        DatabaseUtil.useDatabaseUrlForTests("jdbc:sqlite:" + tmp.resolve("akun.sqlite").toString().replace('\\', '/'));
        reopenApp();
        account(RINA, "rina", "123");       // password pendek dari versi lama
        account(SARI_LAMA, "sari ", "lama");
        account(SARI, "sari", "baru");
    }

    private static void reopenApp() throws Exception {
        try (Connection c = DatabaseUtil.getConnection()) {
            DatabaseUtil.initializeDatabase(c);
        }
    }

    private static void account(int id, String name, String password) throws Exception {
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO users (id, username, password) VALUES (?, ?, ?)")) {
            ps.setInt(1, id);
            ps.setString(2, name);
            ps.setString(3, BCrypt.hashpw(password, BCrypt.gensalt(4)));
            ps.executeUpdate();
        }
    }

    private static void sql(String statement) throws Exception {
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            st.execute(statement);
        }
    }

    private static void waitIsOver() throws Exception {
        sql("UPDATE auth_attempt SET locked_until = '" + Instant.now().minusSeconds(1) + "'");
    }

    private static int signedIn(String name, String password) throws Exception {
        Accounts.Check result = Accounts.signIn(name, password);
        return result.user() == null ? -1 : result.user().getId();
    }

    private static void assertWait(long seconds, Duration wait) {
        assertTrue(wait.toMillis() <= seconds * 1000 && wait.toMillis() > seconds * 1000 - 5000, "jeda " + wait + ", seharusnya " + seconds + " dtk");
    }

    // ---- password

    @Test
    void newPasswordsNeedEightCharactersAndFitBcrypt() {
        assertEquals("Password minimal 8 karakter.", Accounts.passwordProblem("1234567"));
        assertNull(Accounts.passwordProblem("12345678"));
        assertNull(Accounts.passwordProblem("a".repeat(72)));
        String tooLong = "Password terlalu panjang. Maksimal 72 karakter, atau lebih sedikit bila memakai emoji atau huruf khusus.";
        assertEquals(tooLong, Accounts.passwordProblem("a".repeat(73)));
        assertEquals(tooLong, Accounts.passwordProblem("é".repeat(37)), "72 dihitung dalam byte, bukan huruf");
        assertNull(Accounts.passwordProblem("é".repeat(36)));
        assertEquals("Password minimal 8 karakter.", Accounts.passwordProblem("😀😀😀😀"), "satu emoji dihitung satu karakter");
    }

    @Test
    void oldAccountsWithShortPasswordsAndTheDemoAccountCanStillSignIn() throws Exception {
        assertEquals(RINA, signedIn("rina", "123"));
        assertEquals(-1, signedIn("rina", "1234"));
        sql("DELETE FROM users");
        DatabaseUtil.initializeDatabase();
        assertTrue(signedIn(DemoData.USERNAME, DemoData.PASSWORD) > 0);
    }

    @Test
    void fiveWrongPasswordsStartAWaitThatKeepsGrowing() throws Exception {
        for (int i = 1; i <= 4; i++) assertEquals(Duration.ZERO, Accounts.signIn("rina", "salah").delay(), "percobaan " + i);
        assertWait(30, Accounts.signIn("rina", "salah").delay());
        reopenApp();
        assertEquals(-1, signedIn("rina", "123"), "selama jeda, password yang benar pun ditolak");
        assertWait(30, Accounts.signIn("rina", "123").delay());

        for (long seconds : new long[]{60, 120, 240, 480, 900, 900}) {
            waitIsOver();
            assertWait(seconds, Accounts.signIn("rina", "salah").delay());
        }

        waitIsOver();
        assertEquals(RINA, signedIn("rina", "123"));
        assertEquals(Duration.ZERO, Accounts.signIn("rina", "salah").delay(), "hitungan mulai lagi setelah berhasil masuk");
    }

    @Test
    void theWaitOnlyAffectsTheGuessedAccount() throws Exception {
        for (int i = 0; i < 5; i++) Accounts.signIn("rina", "salah");
        assertEquals(SARI, signedIn("sari", "baru"));
        assertEquals(Duration.ZERO, Accounts.signIn("siapa", "salah").delay(), "nama yang tidak ada tidak punya apa pun untuk ditebak");
    }

    @Test
    void accountsSharingANameAreCountedSeparately() throws Exception {
        for (int i = 0; i < 4; i++) Accounts.signIn("sari", "salah");
        assertEquals(SARI_LAMA, signedIn("sari", "lama"));
        assertWait(30, Accounts.signIn("sari", "salah").delay());
        assertEquals(SARI_LAMA, signedIn("sari", "lama"), "akun yang tidak terkunci tetap bisa masuk");
        assertEquals(-1, signedIn("sari", "baru"));
    }

    /** Jam komputer sempat salah ke masa depan: pengguna tidak boleh terkunci sampai tahun itu. */
    @Test
    void aWrongClockCannotLockAnAccountForever() throws Exception {
        for (int i = 0; i < 5; i++) Accounts.signIn("rina", "salah");
        sql("UPDATE auth_attempt SET locked_until = '" + Instant.now().plus(Duration.ofDays(365)) + "'");
        assertEquals(RINA, signedIn("rina", "123"));
    }

    @Test
    void confirmingThePasswordSharesTheSameLimit() throws Exception {
        assertEquals(RINA, Accounts.confirm(RINA, "123").user().getId());
        for (int i = 0; i < 5; i++) assertNull(Accounts.confirm(RINA, "salah").user());
        assertEquals(-1, signedIn("rina", "123"));
        assertNull(Accounts.confirm(999, "123").user());
    }

    // ---- PIN

    @Test
    void thePinLockSurvivesReopeningTheApp() throws Exception {
        PinService.setPin(RINA, "123456");
        for (int left = 2; left >= 0; left--) {
            assertFalse(PinService.verify(RINA, "000000"));
            assertEquals(left, PinService.attemptsLeft(RINA));
        }
        assertWait(60, PinService.lockedFor(RINA));
        reopenApp();
        assertWait(60, PinService.lockedFor(RINA));
        assertFalse(PinService.verify(RINA, "123456"), "PIN yang benar pun ditolak selama terkunci");

        waitIsOver();
        assertFalse(PinService.verify(RINA, "000000"));
        assertWait(120, PinService.lockedFor(RINA));
        waitIsOver();
        assertTrue(PinService.verify(RINA, "123456"));
        assertEquals(3, PinService.attemptsLeft(RINA));
    }

    @Test
    void wrongPinsAreRememberedBeforeTheLock() throws Exception {
        PinService.setPin(RINA, "123456");
        PinService.verify(RINA, "000000");
        PinService.verify(RINA, "000000");
        reopenApp();
        assertEquals(1, PinService.attemptsLeft(RINA));
        assertFalse(PinService.verify(RINA, "12"), "bukan 6 digit");
        assertEquals(1, PinService.attemptsLeft(RINA), "salah ketik jumlah digit tidak mengurangi percobaan");
        assertEquals(3, PinService.attemptsLeft(SARI), "akun lain tidak ikut terhitung");
    }

    @Test
    void aNewPinOpensTheLock() throws Exception {
        PinService.setPin(RINA, "123456");
        for (int i = 0; i < 3; i++) PinService.verify(RINA, "000000");
        PinService.setPin(RINA, "654321");
        assertEquals(Duration.ZERO, PinService.lockedFor(RINA));
        assertTrue(PinService.verify(RINA, "654321"));
        assertFalse(PinService.verify(RINA, "123456"));
    }

    @Test
    void wrongPinsAndWrongPasswordsAreCountedSeparately() throws Exception {
        PinService.setPin(RINA, "123456");
        for (int i = 0; i < 3; i++) PinService.verify(RINA, "000000");
        assertEquals(RINA, signedIn("rina", "123"));
        assertWait(60, PinService.lockedFor(RINA));
    }

    @Test
    void waitsAreWrittenForPeople() {
        assertEquals("30 detik", AttemptLimiter.text(Duration.ofMillis(29_100)));
        assertEquals("1 menit", AttemptLimiter.text(Duration.ofSeconds(60)));
        assertEquals("2 menit", AttemptLimiter.text(Duration.ofSeconds(61)));
        assertEquals("1 detik", AttemptLimiter.text(Duration.ofMillis(3)));
        assertEquals("60 menit", AttemptLimiter.text(Duration.ofHours(1)));
        assertEquals("5 jam", AttemptLimiter.text(Duration.ofMinutes(241)));
    }

    @Test
    void deletingAnAccountForgetsItsAttempts() throws Exception {
        Accounts.signIn("rina", "salah");
        sql("DELETE FROM users WHERE id = 1");
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM auth_attempt")) {
            assertEquals(0, rs.getInt(1));
        }
    }
}
