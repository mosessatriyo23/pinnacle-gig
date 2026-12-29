package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.controller.ProjectController;
import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.CheckBox;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.fx;
import static com.rplbo.ukdw.todolistfix.FxTestSupport.sql;
import static org.junit.jupiter.api.Assertions.*;

/** N-17 dan N-18: semua yang bisa diklik juga bisa dijalankan dari keyboard, dan setiap kolom isian punya nama. */
class KeyboardAccessTest {

    private static final List<String> SCREENS = List.of("todolist", "agent", "reviewplan", "semuatugas", "prioritas",
            "kategori", "proyek", "activitylog", "pengaturan", "tambahtugas", "edittugas", "formkategori", "pengaturanai", "pengaturangmail", "login", "register");

    @TempDir Path dir;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.requireToolkit();
        FxTestSupport.useTemporaryDatabase(dir);
        sql("INSERT INTO kategori (id, nama_kategori, user_id) VALUES (1, 'Logo', 1)");
        sql("INSERT INTO task (judul, deskripsi, prioritas, deadline, idUser, kategori_id) VALUES ('Sketsa', '', 1, '2027-01-04T17:00', 1, 1)");
        fx(() -> { ProjectController.open(1); return null; });
    }

    @Test
    void everyClickableNodeWorksFromTheKeyboardAndHasAName() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String name : SCREENS) {
            for (Node node : fx(() -> nodesOf(FxTestSupport.load(name)))) {
                String where = name + ": " + node.getClass().getSimpleName() + " " + node.getId();
                if (node instanceof ButtonBase b) {
                    boolean acts = b.getOnAction() != null || b instanceof ToggleButton || b instanceof CheckBox;
                    if (!acts || b.getOnMouseClicked() != null) problems.add(where + " hanya bisa diklik mouse");
                    if (blank(b.getText()) && blank(b.getAccessibleText())) problems.add(where + " tanpa nama");
                } else if (node.getOnMouseClicked() != null) {
                    if (node instanceof Control || !node.isFocusTraversable()) problems.add(where + " hanya bisa diklik mouse");
                    String label = node.getAccessibleText();
                    if (blank(label) || label.matches(".*[a-z][A-Z].*")) problems.add(where + " bernama \"" + label + "\"");
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void everyInputFieldHasAName() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String name : SCREENS) {
            List<Node> nodes = fx(() -> nodesOf(FxTestSupport.load(name)));
            Set<Node> labelled = new HashSet<>();
            for (Node node : nodes) if (node instanceof Label l && l.getLabelFor() != null) labelled.add(l.getLabelFor());
            for (Node node : nodes) {
                boolean input = node instanceof TextInputControl || node instanceof ComboBoxBase<?>;
                if (input && !labelled.contains(node) && blank(node.getAccessibleText())) {
                    problems.add(name + ": " + node.getClass().getSimpleName() + " " + node.getId());
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void enterAndSpaceRunAButtonOnce() throws Exception {
        for (KeyCode key : List.of(KeyCode.ENTER, KeyCode.SPACE)) {
            assertEquals(1, fx(() -> {
                Screen login = FxTestSupport.load("login");
                AtomicInteger runs = new AtomicInteger();
                ButtonBase button = login.node("loginButton");
                assertNull(button.getOnKeyPressed(), "handler tombol tambahan membuat aksi jalan dua kali");
                button.setOnAction(e -> runs.incrementAndGet());
                press(button, key);
                return runs.get();
            }), "Tombol Masuk dengan " + key);
        }
    }

    @Test
    void linksOnTheAuthScreensAreRealLinks() throws Exception {
        assertInstanceOf(Hyperlink.class, fx(() -> FxTestSupport.load("login").<Node>node("registerLink")));
        assertInstanceOf(Hyperlink.class, fx(() -> FxTestSupport.load("register").<Node>node("loginLink")));
    }

    private static void press(Node node, KeyCode key) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
            Event.fireEvent(node, new KeyEvent(type, "", "", key, false, false, false, false));
        }
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    /** Semua node milik aplikasi; bagian dalam kontrol (misalnya editor DatePicker) dilewati. */
    private static List<Node> nodesOf(Screen screen) {
        List<Node> nodes = new ArrayList<>();
        collect(screen.root(), nodes);
        return nodes;
    }

    private static void collect(Node node, List<Node> nodes) {
        nodes.add(node);
        if (node instanceof ScrollPane sp) {
            if (sp.getContent() != null) collect(sp.getContent(), nodes);
        } else if (node instanceof Parent p && !(node instanceof TextInputControl) && !(node instanceof ComboBoxBase<?>)
                && !(node instanceof Labeled)) {
            for (Node child : p.getChildrenUnmodifiable()) collect(child, nodes);
        }
    }
}
