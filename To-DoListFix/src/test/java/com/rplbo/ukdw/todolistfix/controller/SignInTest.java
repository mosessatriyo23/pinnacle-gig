package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DemoData;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.file.Path;
import java.sql.Connection;
import java.util.UUID;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Masuk dan daftar lewat layar aslinya. */
class SignInTest {

    @TempDir
    Path tmp;

    @BeforeEach
    void setUp() throws Exception {
        System.setProperty("pinnacle.prefs.node", "pinnacle-test-" + UUID.randomUUID());
        requireToolkit();
        useTemporaryDatabase(tmp);
        SessionHelper.setCurrentUser(-1);
    }

    @AfterEach
    void tearDown() throws Exception {
        useMainWindow(null);
        SessionHelper.clearUserId();
        java.util.prefs.Preferences.userRoot().node(System.getProperty("pinnacle.prefs.node")).removeNode();
        System.clearProperty("pinnacle.prefs.node");
    }

    private static void account(int id, String name, String password) throws Exception {
        sql("INSERT INTO users (id, username, password) VALUES (" + id + ", '" + name + "', '"
                + BCrypt.hashpw(password, BCrypt.gensalt(4)) + "')");
    }

    /** Mengisi kolom lalu menekan tombolnya, dan menunggu sampai ada pesan atau layar berganti. */
    private static Scene submit(Screen s, String button, String... fields) throws Exception {
        Scene scene = fx(() -> s.root().getScene());
        fx(() -> {
            Stage window = new Stage();
            window.setScene(scene);
            useMainWindow(window);
            for (int i = 0; i < fields.length; i += 2) s.<TextField>node(fields[i]).setText(fields[i + 1]);
            s.<Button>node(button).fire();
            return null;
        });
        waitFor("jawaban", () -> !s.<Button>node(button).isDisabled()
                && (scene.getRoot() != s.root() || !s.<Label>node("errorLabel").getText().isEmpty()));
        return scene;
    }

    private static String login(String name, String password) throws Exception {
        Screen s = fx(() -> load("login"));
        submit(s, "loginButton", "usernameField", name, "passwordField", password);
        return fx(() -> s.<Label>node("errorLabel").getText());
    }

    private static Screen register(String name, String password, String repeat) throws Exception {
        Screen s = fx(() -> load("register"));
        submit(s, "registerButton", "usernameField", name, "passwordField", password, "confirmPasswordField", repeat);
        return s;
    }

    /** Petunjuknya tidak boleh menawarkan akun yang tidak bisa dipakai masuk. */
    @Test
    void theDemoAccountIsOfferedOnlyWhenItExists() throws Exception {
        sql("DELETE FROM users");
        assertFalse(fx(() -> load("login").<Label>node("lblDemo").isVisible()), "data dari versi lama tidak punya akun ini");
        try (Connection c = DatabaseUtil.getConnection()) { DemoData.seedIfEmpty(c); }
        Label hint = fx(() -> load("login").node("lblDemo"));
        assertTrue(hint.isVisible());
        assertEquals("Coba dulu dengan akun demo:  juri  /  juri12345", hint.getText());
        assertEquals("", login("juri", "juri12345"));
    }

    private static String message(Screen s) throws Exception {
        return fx(() -> s.<Label>node("errorLabel").getText());
    }

    @Test
    void sameNameWithSpacesIsTaken() throws Exception {
        account(5, "demo", "rahasia");
        Screen s = register("demo ", "lain1234", "lain1234");
        assertEquals("Username \"demo\" sudah dipakai. Pilih yang lain.", message(s));
        assertEquals(1, count("SELECT COUNT(*) FROM users WHERE TRIM(username) = 'demo'"));
    }

    @Test
    void messagesAreInIndonesian() throws Exception {
        assertEquals("Isi username dan password dulu.", login("", ""));
        assertEquals("Username atau password salah.", login("siapa", "salah"));
        assertEquals("Isi semua kolom dulu.", message(register("  ", "a", "a")));
        assertEquals("Kedua password belum sama.", message(register("budi", "a", "b")));
    }

    @Test
    void newPasswordsAreCheckedBeforeSaving() throws Exception {
        assertEquals("Password minimal 8 karakter.", message(register("budi", "1234567", "1234567")));
        assertTrue(message(register("budi", "a".repeat(73), "a".repeat(73))).startsWith("Password terlalu panjang."));
        assertEquals(0, count("SELECT COUNT(*) FROM users WHERE username = 'budi'"));
    }

    @Test
    void repeatedWrongPasswordsMustWait() throws Exception {
        account(5, "demo", "123"); // password pendek dari versi lama
        for (int i = 0; i < 4; i++) assertEquals("Username atau password salah.", login("demo", "salah"));
        assertEquals("Terlalu banyak percobaan yang salah. Coba lagi dalam 30 detik.", login("demo", "salah"));
        assertTrue(login("demo", "123").startsWith("Terlalu banyak percobaan yang salah."), "berlaku juga di layar yang dibuka ulang");
        assertEquals(-1, SessionHelper.getUserId());
        sql("UPDATE auth_attempt SET locked_until = '2000-01-01T00:00:00Z'");
        login("demo", "123");
        assertEquals(5, SessionHelper.getUserId());
    }

    @Test
    void registeringLeadsStraightToSignIn() throws Exception {
        Screen s = fx(() -> load("register"));
        Scene scene = submit(s, "registerButton", "usernameField", " budi ", "passwordField", "rahasia1", "confirmPasswordField", "rahasia1");
        Parent login = fx(scene::getRoot);
        assertNotSame(s.root(), login, "harus pindah ke halaman login");
        fx(() -> {
            assertEquals("budi", ((TextField) login.lookup("#usernameField")).getText());
            Label message = (Label) login.lookup("#errorLabel");
            assertEquals("Akun \"budi\" sudah dibuat. Masuk dengan password barumu.", message.getText());
            assertTrue(message.getStyleClass().contains("auth-success"), message.getStyleClass().toString());
            assertFalse(message.getStyleClass().contains("auth-error"));
            return null;
        });
        login("budi", "rahasia1");
        assertEquals(count("SELECT id FROM users WHERE username = 'budi'"), SessionHelper.getUserId());
    }

    @Test
    void oldAccountsCanStillSignIn() throws Exception {
        account(5, "sari ", "lama123");   // versi lama menyimpan spasi di belakang nama
        account(6, "sari", "baru123");
        for (String typed : new String[]{"sari ", "sari"}) {
            login(typed, "lama123");
            assertEquals(5, SessionHelper.getUserId(), "akun lama lewat \"" + typed + "\"");
            login(typed, "baru123");
            assertEquals(6, SessionHelper.getUserId(), "akun baru lewat \"" + typed + "\"");
        }
        SessionHelper.setCurrentUser(-1);
        assertEquals("Username atau password salah.", login("sari", "salah"));
        assertEquals(-1, SessionHelper.getUserId());
    }

    @Test
    void passwordCheckDoesNotFreezeTheScreen() throws Exception {
        account(5, "demo", "rahasia");
        Screen s = fx(() -> load("login"));
        fx(() -> {
            s.<TextField>node("usernameField").setText("demo");
            s.<TextField>node("passwordField").setText("salah");
            s.<Button>node("loginButton").fire();
            assertTrue(s.<Button>node("loginButton").isDisabled(), "tombol harus nonaktif selama password diperiksa");
            assertTrue(s.<Hyperlink>node("registerLink").isDisabled());
            return null;
        });
        waitFor("tombol aktif lagi", () -> !s.<Button>node("loginButton").isDisabled());
        assertEquals("Username atau password salah.", message(s));
    }
}
