package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.PinService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.file.Path;
import java.sql.Connection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** F-16: menyetujui dengan PIN, kunci yang bertahan, serta ganti dan lupa PIN lewat password akun. */
class PinDialogTest {

    @TempDir
    Path tmp;
    private Stage owner;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        sql("UPDATE users SET password = '" + BCrypt.hashpw("rahasia-rina", BCrypt.gensalt(4)) + "' WHERE id = 1");
        fx(() -> {
            owner = new Stage();
            owner.setScene(load("akun").root().getScene());
            owner.setOpacity(0);
            owner.show();
            return null;
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        SessionHelper.setCurrentUser(-1);
        if (owner != null) fx(() -> { List.copyOf(Window.getWindows()).forEach(Window::hide); return null; });
    }

    private CompletableFuture<Boolean> approve() {
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                answer.complete(PinDialog.approve(owner, 1));
            } catch (Exception e) {
                answer.completeExceptionally(e);
            }
        });
        return answer;
    }

    /** Dialog yang sedang tampil dengan judul ini. */
    private static DialogPane dialog(String title) throws Exception {
        waitFor("dialog " + title, () -> find(title) != null);
        return fx(() -> find(title));
    }

    private static DialogPane find(String title) {
        return Window.getWindows().stream().filter(w -> w.isShowing() && w instanceof Stage s && title.equals(s.getTitle()))
                .map(w -> w.getScene().getRoot()).filter(DialogPane.class::isInstance).map(DialogPane.class::cast).findFirst().orElse(null);
    }

    /** Mengisi kolom, menekan tombol utama, lalu mengembalikan pesan di dialog. */
    private static String submit(DialogPane dialog, String... fields) throws Exception {
        return fx(() -> {
            for (int i = 0; i < fields.length; i += 2) ((TextField) dialog.lookup("#" + fields[i])).setText(fields[i + 1]);
            button(dialog, ButtonBar.ButtonData.OK_DONE).fire();
            return message(dialog);
        });
    }

    private static Button button(DialogPane dialog, ButtonBar.ButtonData kind) {
        return (Button) dialog.lookupButton(dialog.getButtonTypes().stream().filter(b -> b.getButtonData() == kind).findFirst().orElseThrow());
    }

    private static String message(DialogPane dialog) { return ((Label) dialog.lookup("#formMessage")).getText(); }

    @Test
    void wrongPinsAreCountedAcrossPages() throws Exception {
        PinService.setPin(1, "123456");
        CompletableFuture<Boolean> first = approve();
        DialogPane dialog = dialog("Masukkan PIN");
        assertEquals("PIN harus 6 digit angka.", submit(dialog, "pinField", "12"));
        assertEquals("PIN salah. Sisa percobaan: 2.", submit(dialog, "pinField", "000000"));
        assertEquals("PIN salah. Sisa percobaan: 1.", submit(dialog, "pinField", "000000"));
        fx(() -> { button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });
        assertFalse(first.get(5, TimeUnit.SECONDS));

        CompletableFuture<Boolean> second = approve(); // halaman dibuka ulang
        DialogPane again = dialog("Masukkan PIN");
        String locked = submit(again, "pinField", "000000");
        assertEquals("PIN terkunci karena terlalu sering salah. Coba lagi dalam 1 menit, atau pilih Lupa PIN.", locked);
        assertTrue(submit(again, "pinField", "123456").startsWith("PIN terkunci"), "PIN yang benar pun ditolak");
        fx(() -> { button(again, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });
        assertFalse(second.get(5, TimeUnit.SECONDS));

        try (Connection c = DatabaseUtil.getConnection()) { DatabaseUtil.initializeDatabase(c); } // aplikasi dibuka ulang
        CompletableFuture<Boolean> third = approve();
        DialogPane reopened = dialog("Masukkan PIN");
        assertTrue(fx(() -> message(reopened)).startsWith("PIN terkunci"), "langsung dijelaskan saat dibuka");
        sql("UPDATE auth_attempt SET locked_until = '2000-01-01T00:00:00Z'");
        submit(reopened, "pinField", "123456");
        assertTrue(third.get(5, TimeUnit.SECONDS));
    }

    @Test
    void aForgottenPinIsReplacedWithTheAccountPassword() throws Exception {
        PinService.setPin(1, "123456");
        for (int i = 0; i < 3; i++) PinService.verify(1, "000000");
        CompletableFuture<Boolean> answer = approve();
        DialogPane enter = dialog("Masukkan PIN");
        Platform.runLater(() -> ((Hyperlink) enter.lookup("#forgotPin")).fire());
        DialogPane forgot = dialog("Lupa PIN");
        assertEquals("Isi password akunmu.", submit(forgot, "pinField", "654321", "repeatField", "654321"));
        assertEquals("Kedua PIN belum sama.", submit(forgot, "passwordField", "salah", "repeatField", "654320"));
        assertEquals("Password akun salah.", submit(forgot, "repeatField", "654321"));
        assertFalse(PinService.verify(1, "654321"), "PIN belum berubah");
        submit(forgot, "passwordField", "rahasia-rina");
        waitFor("dialog lupa PIN tertutup", () -> find("Lupa PIN") == null);

        assertEquals("PIN baru tersimpan. Masukkan PIN barumu untuk melanjutkan.", fx(() -> message(enter)));
        assertFalse(answer.isDone(), "mengganti PIN belum berarti menyetujui rencana");
        submit(enter, "pinField", "654321");
        assertTrue(answer.get(5, TimeUnit.SECONDS));
    }

    @Test
    void guessingThePasswordThroughForgotPinIsLimitedToo() throws Exception {
        PinService.setPin(1, "123456");
        CompletableFuture<Boolean> closed = new CompletableFuture<>();
        Platform.runLater(() -> closed.complete(PinDialog.change(owner, 1, "Ganti PIN")));
        DialogPane change = dialog("Ganti PIN");
        for (int i = 0; i < 4; i++) {
            assertEquals("Password akun salah.", submit(change, "passwordField", "salah", "pinField", "654321", "repeatField", "654321"));
        }
        assertEquals("Terlalu banyak percobaan yang salah. Coba lagi dalam 30 detik.", submit(change));
        assertTrue(submit(change, "passwordField", "rahasia-rina").startsWith("Terlalu banyak percobaan"));
        fx(() -> { button(change, ButtonBar.ButtonData.CANCEL_CLOSE).fire(); return null; });
        assertFalse(closed.get(5, TimeUnit.SECONDS));
        assertTrue(PinService.verify(1, "123456"), "PIN lama tetap berlaku");
    }

    @Test
    void theFirstPinIsCreatedWhileApproving() throws Exception {
        CompletableFuture<Boolean> answer = approve();
        DialogPane create = dialog("Buat PIN persetujuan");
        waitFor("kursor di kolom pertama", () -> create.getScene().getFocusOwner() == create.lookup("#pinField"));
        assertEquals("PIN harus 6 digit angka.", submit(create, "pinField", "abc", "repeatField", "abc"));
        assertEquals("Kedua PIN belum sama.", submit(create, "pinField", "123456", "repeatField", "123457"));
        assertFalse(PinService.hasPin(1));
        submit(create, "repeatField", "123456");
        assertTrue(answer.get(5, TimeUnit.SECONDS));
        assertTrue(PinService.verify(1, "123456"));
    }

    @Test
    void theAccountPageIsOpenedFromTheSidebar() throws Exception {
        Screen home = fx(() -> load("todolist"));
        Node card = fx(() -> home.root().lookup(".user-card"));
        assertEquals("Akun dan privasi", card.getAccessibleText());
        assertNotNull(card.getOnMouseClicked());
        assertTrue(card.isFocusTraversable());
        assertEquals("Buat PIN", fx(() -> load("akun").<Button>node("btnPin").getText()));
        PinService.setPin(1, "123456");
        assertEquals("Ganti PIN", fx(() -> load("akun").<Button>node("btnPin").getText()));
    }
}
