package com.rplbo.ukdw.todolistfix.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/** Identitas sesi di memori dan token "Ingat saya". Memakai node Preferences dan database sementara. */
class SessionHelperTest {

    @TempDir
    Path tmp;
    private String node;

    @BeforeEach
    void setUp() throws Exception {
        node = "pinnacle-test-" + System.nanoTime();
        System.setProperty("pinnacle.prefs.node", node);
        DatabaseUtil.useDatabaseUrlForTests("jdbc:sqlite:" + tmp.resolve("s.sqlite").toString().replace('\\', '/'));
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            DatabaseUtil.initializeDatabase(c);
            st.execute("INSERT INTO users (id, username, password) VALUES (1, 'rina', 'x'), (2, 'budi', 'x')");
        }
        SessionHelper.setCurrentUser(-1);
    }

    @AfterEach
    void tearDown() throws Exception {
        Preferences.userRoot().node(node).removeNode();
        System.clearProperty("pinnacle.prefs.node");
        SessionHelper.setCurrentUser(-1);
    }

    private Preferences prefs() {
        return Preferences.userRoot().node(node);
    }

    @Test
    void withoutRememberTheAppAsksToLoginAgain() {
        SessionHelper.login(1, false);
        assertEquals(1, SessionHelper.getUserId());
        SessionHelper.setCurrentUser(-1); // aplikasi ditutup
        assertEquals(-1, SessionHelper.restoreRememberedUser());
        assertNull(prefs().get("rememberToken", null));
    }

    @Test
    void rememberRestoresTheSameUser() throws Exception {
        SessionHelper.login(1, true);
        String token = prefs().get("rememberToken", null);
        assertNotNull(token);
        SessionHelper.setCurrentUser(-1);
        assertEquals(1, SessionHelper.restoreRememberedUser());
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT token_hash FROM remember_token")) {
            assertTrue(rs.next());
            assertNotEquals(token, rs.getString(1), "database hanya menyimpan hash token");
        }
    }

    @Test
    void editingTheRegistryCannotSwitchAccounts() {
        SessionHelper.login(1, true);
        SessionHelper.setCurrentUser(-1);
        prefs().putInt("userId", 2);                 // cara lama: userId mentah
        prefs().put("rememberToken", "tebakan-acak"); // token palsu
        assertEquals(-1, SessionHelper.restoreRememberedUser());
        assertEquals(-1, prefs().getInt("userId", -1), "kunci userId lama dihapus");
    }

    @Test
    void logoutForgetsTheDevice() {
        SessionHelper.login(1, true);
        SessionHelper.clearUserId();
        assertEquals(-1, SessionHelper.getUserId());
        assertEquals(-1, SessionHelper.restoreRememberedUser());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        SessionHelper.login(1, true);
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            st.execute("UPDATE remember_token SET expires_at = '2000-01-01T00:00'");
        }
        SessionHelper.setCurrentUser(-1);
        assertEquals(-1, SessionHelper.restoreRememberedUser());
    }

    @Test
    void deletingTheUserRemovesItsTokens() throws Exception {
        SessionHelper.login(2, true);
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            st.execute("DELETE FROM users WHERE id = 2");
        }
        SessionHelper.setCurrentUser(-1);
        assertEquals(-1, SessionHelper.restoreRememberedUser());
    }
}
