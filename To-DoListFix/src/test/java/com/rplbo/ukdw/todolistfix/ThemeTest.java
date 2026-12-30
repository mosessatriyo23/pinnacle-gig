package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.Theme;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Tombol mode terang di kanan atas berlaku untuk halaman, dialog, dan daftar pilihan, dan diingat. */
class ThemeTest {

    @TempDir
    Path tmp;

    @BeforeEach
    void setUp() throws Exception {
        System.setProperty("pinnacle.prefs.node", "pinnacle-test-" + UUID.randomUUID());
        requireToolkit();
        useTemporaryDatabase(tmp);
    }

    @AfterEach
    void tearDown() throws Exception {
        SessionHelper.setCurrentUser(-1);
        Preferences.userRoot().node(System.getProperty("pinnacle.prefs.node")).removeNode();
        System.clearProperty("pinnacle.prefs.node");
    }

    private static boolean light(Parent root) { return root.getStyleClass().contains("light"); }

    @Test
    void theButtonSwitchesEveryWindowAndIsRemembered() throws Exception {
        fx(() -> {
            Theme.install();
            Stage main = new Stage(), dialog = new Stage();
            try {
                main.setOpacity(0);
                dialog.setOpacity(0);
                Parent page = load("tambahtugas").root();
                page.getScene().setRoot(new StackPane());
                main.setScene(new Scene(page));
                main.show();
                Button button = (Button) page.lookup("#btnTheme");
                assertEquals("Mode terang", button.getAccessibleText());
                assertFalse(light(page));

                button.fire();
                assertTrue(light(page));
                assertEquals("Mode gelap", button.getAccessibleText());

                dialog.setScene(new Scene(new StackPane()));
                dialog.show();
                assertTrue(light(dialog.getScene().getRoot()), "dialog yang dibuka sesudahnya");
                ((ComboBox<?>) page.lookup(".combo-box")).show();
                assertTrue(Window.getWindows().stream().allMatch(w -> light(w.getScene().getRoot())), "daftar pilihan");
                assertEquals(3, Window.getWindows().size());

                Parent next = load("kategori").root();
                next.getScene().setRoot(new StackPane());
                main.getScene().setRoot(next);
                assertTrue(light(next), "halaman berikutnya");

                Theme.use(null); // seperti aplikasi yang dibuka lagi
                assertTrue(Theme.isLight());
                ((Button) next.lookup("#btnTheme")).fire();
                assertFalse(light(next));
                assertFalse(light(dialog.getScene().getRoot()), "dialog yang sudah terbuka");
            } finally {
                List.copyOf(Window.getWindows()).forEach(Window::hide);
            }
            return null;
        });
    }
}
