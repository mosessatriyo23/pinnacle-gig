package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Tugas selesai pindah ke arsip dan selalu bisa dikembalikan. */
class TaskArchiveTest {

    private static final String ACTIVE = "SELECT COUNT(*) FROM task WHERE progress = 'Belum Selesai'";

    @TempDir
    Path tmp;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
    }

    @AfterEach
    void tearDown() {
        SessionHelper.setCurrentUser(-1);
    }

    private static void task(int id, String title, String progress) throws Exception {
        sql("INSERT INTO task (id, judul, idUser, progress) VALUES (" + id + ", '" + title + "', 1, '" + progress + "')");
    }

    private static <T extends Node> List<T> all(Parent root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Node n : root.getChildrenUnmodifiable()) {
            if (type.isInstance(n)) found.add(type.cast(n));
            if (n instanceof Parent p) found.addAll(all(p, type));
        }
        return found;
    }

    private static Button button(Parent root, String text) {
        root.applyCss();
        root.layout();
        return all(root, Button.class).stream().filter(b -> text.equals(b.getText()) && b.isVisible()).findFirst()
                .orElseThrow(() -> new AssertionError("tombol tidak ada: " + text));
    }

    private static List<String> titles(Screen s) throws Exception {
        return fx(() -> s.<TableView<Task>>node("tabell").getItems().stream().map(Task::getJudul).toList());
    }

    private static String placeholder(Screen s) throws Exception {
        return fx(() -> ((Label) s.<TableView<Task>>node("tabell").getPlaceholder()).getText());
    }

    /** Menekan "Selesai" di baris pertama, lalu menyetujui dialognya. @return teks dialog. */
    private static String finishFirstTask(Screen s) throws Exception {
        Button finish = fx(() -> button(s.root(), "Selesai"));
        Platform.runLater(finish::fire);
        waitFor("dialog konfirmasi", () -> Window.getWindows().stream().anyMatch(Window::isShowing));
        return fx(() -> {
            Parent dialog = Window.getWindows().stream().filter(Window::isShowing).findFirst().orElseThrow().getScene().getRoot();
            String text = all(dialog, Labeled.class).stream().map(Labeled::getText).collect(Collectors.joining("\n"));
            button(dialog, "Tandai selesai").fire();
            return text;
        });
    }

    @Test
    void finishingATaskSaysItIsArchivedAndCanBeUndone() throws Exception {
        task(1, "Sketsa logo", "Belum Selesai");
        Screen s = fx(() -> load("semuatugas"));

        String question = finishFirstTask(s);
        assertFalse(question.toLowerCase().contains("hapus"), question);
        assertTrue(question.contains("Sketsa logo"), question);
        waitFor("tugas diarsipkan", () -> s.<TableView<Task>>node("tabell").getItems().isEmpty());
        assertEquals(0, count(ACTIVE));

        assertTrue(fx(() -> s.<Label>node("lblUndo").getText()).contains("Sketsa logo"));
        fx(() -> { s.<Button>node("btnUndo").fire(); return null; });
        assertEquals(List.of("Sketsa logo"), titles(s));
        assertEquals(1, count(ACTIVE));
        assertFalse(fx(() -> s.<Node>node("undoBar").isVisible()));
    }

    @Test
    void archivedTasksCanBeSeenAndRestored() throws Exception {
        task(1, "Aktif", "Belum Selesai");
        task(2, "Sudah beres", "Selesai");
        Screen s = fx(() -> load("semuatugas"));
        ToggleButton archive = s.node("btnArsip");
        assertEquals("Arsip selesai (1)", fx(archive::getText));
        fx(() -> { archive.fire(); return null; });
        assertEquals(List.of("Sudah beres"), titles(s));

        fx(() -> { button(s.root(), "Kembalikan").fire(); return null; });
        assertEquals(List.of(), titles(s));
        assertEquals(2, count(ACTIVE));
        fx(() -> { s.<ToggleButton>node("btnAktif").fire(); return null; });
        assertEquals(List.of("Sudah beres", "Aktif"), titles(s).stream().sorted(java.util.Comparator.reverseOrder()).toList());
        assertEquals("Tugas aktif (2)", fx(() -> s.<ToggleButton>node("btnAktif").getText()));
    }

    @Test
    void oneViewIsAlwaysSelected() throws Exception {
        Screen s = fx(() -> load("semuatugas"));
        ToggleButton active = s.node("btnAktif");
        fx(() -> { active.fire(); return null; });
        assertTrue(fx(active::isSelected));
    }

    @Test
    void everyEmptyStateHasItsOwnMessage() throws Exception {
        Screen s = fx(() -> load("semuatugas"));
        assertTrue(placeholder(s).startsWith("Belum ada tugas."), placeholder(s));
        fx(() -> { s.<ToggleButton>node("btnArsip").fire(); return null; });
        assertTrue(placeholder(s).startsWith("Belum ada tugas selesai."), placeholder(s));

        task(1, "Sketsa logo", "Belum Selesai");
        Screen filtered = fx(() -> {
            Screen screen = load("semuatugas");
            screen.<TextField>node("searchFieldSemuaTugas").setText("batik");
            return screen;
        });
        assertEquals("Tidak ada tugas aktif dengan judul \"batik\".", placeholder(filtered));
    }

    @Test
    void emptyActiveListSaysTheWorkIsDone() throws Exception {
        task(1, "Sketsa logo", "Selesai");
        Screen s = fx(() -> load("semuatugas"));
        assertTrue(placeholder(s).startsWith("Semua tugas sudah selesai."), placeholder(s));
    }

    @Test
    void archiveOnlyShowsTheOwnersTasks() throws Exception {
        sql("INSERT INTO users (id, username, password) VALUES (2, 'lain', 'x')");
        sql("INSERT INTO task (judul, idUser, progress) VALUES ('Milik orang lain', 2, 'Selesai')");
        Screen s = fx(() -> load("semuatugas"));
        fx(() -> { s.<ToggleButton>node("btnArsip").fire(); return null; });
        assertEquals(List.of(), titles(s));
    }
}
