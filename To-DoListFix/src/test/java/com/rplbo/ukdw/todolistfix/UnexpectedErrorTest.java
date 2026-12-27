package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Kesalahan yang tidak ditangani tidak boleh hilang diam-diam. */
class UnexpectedErrorTest {

    @TempDir
    Path tmp;
    private final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();

    @AfterEach
    void tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previous);
        AppLog.close();
    }

    private static String text(Node node) {
        StringBuilder sb = new StringBuilder(node instanceof Labeled l && l.getText() != null ? l.getText() + "\n" : "");
        if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(c -> sb.append(text(c)));
        return sb.toString();
    }

    @Test
    void uncaughtErrorIsLoggedAndShownOnce() throws Exception {
        requireToolkit();
        AppLog.init(tmp);
        ToDoListApplication.installErrorHandler();
        for (int i = 0; i < 3; i++) {
            Platform.runLater(() -> { throw new IllegalStateException("isi brief klien"); });
        }
        AtomicReference<List<Window>> dialogs = new AtomicReference<>(List.of());
        waitFor("dialog kesalahan", () -> {
            Platform.runLater(() -> dialogs.set(Window.getWindows().stream().filter(Window::isShowing).toList()));
            return !dialogs.get().isEmpty();
        });
        assertEquals(1, dialogs.get().size(), "satu dialog untuk kesalahan beruntun");
        String shown = fx(() -> {
            String t = text(dialogs.get().get(0).getScene().getRoot());
            dialogs.get().forEach(w -> ((Stage) w).close());
            return t;
        });
        assertTrue(shown.contains("Terjadi kesalahan"), shown);
        assertTrue(shown.contains(tmp.toString()), shown);

        String log = Files.readString(tmp.resolve("pinnacle-0.log"));
        assertTrue(log.contains("IllegalStateException"), log);
        assertFalse(log.contains("isi brief klien"), log);
    }
}
