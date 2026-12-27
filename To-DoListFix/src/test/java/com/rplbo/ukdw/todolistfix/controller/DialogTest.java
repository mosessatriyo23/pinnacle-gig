package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Semua dialog memakai satu gaya, punya jendela pemilik, dan tombolnya menyebut aksinya. */
class DialogTest {

    @TempDir
    Path tmp;
    private Stage owner;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
    }

    @AfterEach
    void tearDown() throws Exception {
        SessionHelper.setCurrentUser(-1);
        if (owner != null) fx(() -> { owner.close(); return null; }); // tanpa layar, setUp dilewati tetapi tearDown tetap berjalan
    }

    private void showOwner(Screen screen) {
        owner = new Stage();
        owner.setScene(screen.root().getScene());
        owner.setOpacity(0); // tidak mengganggu layar saat test berjalan
        owner.show();
    }

    private Stage dialog() throws Exception {
        waitFor("dialog tampil", () -> dialogs().findFirst().isPresent());
        return fx(() -> dialogs().findFirst().orElseThrow());
    }

    private Stream<Stage> dialogs() {
        return Window.getWindows().stream().filter(w -> w != owner && w.isShowing()).map(Stage.class::cast);
    }

    private static Button button(Stage dialog, String id) {
        return (Button) dialog.getScene().getRoot().lookup("#" + id);
    }

    /** Membuka dialog dari FX thread; hasilnya selesai saat dialog ditutup. */
    private static CompletableFuture<Boolean> open(Supplier<Boolean> dialog) {
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        Platform.runLater(() -> answer.complete(dialog.get()));
        return answer;
    }

    private static void press(Stage dialog, KeyCode key) throws Exception {
        fx(() -> {
            Node target = dialog.getScene().getFocusOwner();
            for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
                Event.fireEvent(target, new KeyEvent(type, "", "", key, false, false, false, false));
            }
            return null;
        });
    }

    @Test
    void deletingAsksWithADangerButtonThatIsNotTheDefault() throws Exception {
        sql("INSERT INTO task (id, judul, idUser, progress) VALUES (1, 'Sketsa logo', 1, 'Belum Selesai')");
        fx(() -> { showOwner(load("semuatugas")); return null; });
        CompletableFuture<Boolean> answer = open(() ->
                DialogUtil.showDanger("Hapus tugas?", "\"Sketsa logo\" dihapus permanen.", "Hapus tugas"));

        Stage dialog = dialog();
        assertSame(owner, fx(dialog::getOwner), "dialog harus menempel pada jendela aplikasi");
        Button delete = fx(() -> button(dialog, "btnOk"));
        Button cancel = fx(() -> button(dialog, "btnCancel"));
        assertEquals("Hapus tugas", delete.getText());
        assertEquals("Batal", cancel.getText());
        assertTrue(delete.getStyleClass().contains("btn-danger"), delete.getStyleClass().toString());
        assertFalse(delete.isDefaultButton());
        assertTrue(cancel.isDefaultButton());

        press(dialog, KeyCode.ENTER);
        assertFalse(answer.get(5, TimeUnit.SECONDS), "Enter tidak boleh menghapus");
    }

    @Test
    void confirmationButtonsNameTheirAction() throws Exception {
        fx(() -> { showOwner(load("semuatugas")); return null; });
        CompletableFuture<Boolean> answer = open(() -> DialogUtil.showConfirm("Tandai selesai?", "Bisa dikembalikan.", "Tandai selesai"));
        Stage dialog = dialog();
        assertEquals("Tandai selesai", fx(() -> button(dialog, "btnOk").getText()));
        fx(() -> { button(dialog, "btnOk").fire(); return null; });
        assertTrue(answer.get(5, TimeUnit.SECONDS));
    }

    @Test
    void longMessagesAreShownInFull() throws Exception {
        String message = "Tugas dan proyek tetap aman. ".repeat(12).trim();
        fx(() -> { showOwner(load("semuatugas")); return null; });
        CompletableFuture<Boolean> closed = open(() -> { DialogUtil.showError("Rencana tidak dijalankan", message); return true; });
        Stage dialog = dialog();
        Label label = fx(() -> (Label) dialog.getScene().getRoot().lookup("#lblMessage"));
        assertTrue(fx(() -> label.getHeight() + 0.5 >= label.prefHeight(label.getWidth())), "pesan terpotong");
        fx(() -> { button(dialog, "btnOk").fire(); return null; });
        assertTrue(closed.get(5, TimeUnit.SECONDS));
    }

    @Test
    void databaseErrorsStayInTheLog() throws Exception {
        fx(() -> { showOwner(load("kategori")); return null; });
        CompletableFuture<Boolean> closed = open(() -> { DialogUtil.showFailure("Proyek tidak tersimpan"); return true; });
        Stage dialog = dialog();
        String message = fx(() -> ((Label) dialog.getScene().getRoot().lookup("#lblMessage")).getText());
        assertTrue(message.startsWith("Coba lagi."), message);
        fx(() -> { button(dialog, "btnOk").fire(); return null; });
        assertTrue(closed.get(5, TimeUnit.SECONDS));
    }
}
