package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Dashboard menunjukkan apa yang harus dikerjakan dulu. */
class DashboardTest {

    @TempDir
    Path tmp;
    private boolean ready;
    private final LocalDate today = LocalDate.now();

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        ready = true;
        useTemporaryDatabase(tmp);
    }

    @AfterEach
    void tearDown() throws Exception {
        SessionHelper.setCurrentUser(-1);
        if (ready) fx(() -> { List.copyOf(Window.getWindows()).forEach(Window::hide); return null; });
    }

    private static void task(String title, Object date, boolean priority) throws Exception {
        sql("INSERT INTO task (judul, idUser, prioritas, deadline, progress) VALUES ('" + title + "', 1, " + (priority ? 1 : 0)
                + ", " + (date == null ? "NULL" : "'" + date + "T23:59'") + ", 'Belum Selesai')");
    }

    /** Semua teks yang terlihat di dalam node, berurutan. */
    static String text(Node node) {
        if (!node.isVisible()) return "";
        String own = node instanceof Labeled l && l.getText() != null ? l.getText() + "|" : "";
        return node instanceof Parent p
                ? own + String.join("", p.getChildrenUnmodifiable().stream().map(DashboardTest::text).toList()) : own;
    }

    private static Stream<Node> all(Node node) {
        return node instanceof Parent p
                ? Stream.concat(Stream.of(node), p.getChildrenUnmodifiable().stream().flatMap(DashboardTest::all)) : Stream.of(node);
    }

    private static List<String> rows(Screen s, String list) {
        return s.<VBox>node(list).lookupAll(".list-row").stream().map(DashboardTest::text).toList();
    }

    private static void click(Node node) {
        Event.fireEvent(node, new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null));
    }

    @Test
    void nearestDeadlineComesFirstWithAShortDate() throws Exception {
        task("Tanpa tanggal", null, false);
        task("Lusa lagi", today.plusDays(9), true);
        task("Kirim besok", today.plusDays(1), false);
        task("Kirim hari ini", today, false);
        task("Lewat", today.minusDays(2), false);
        Screen s = fx(() -> load("todolist"));

        List<String> rows = fx(() -> rows(s, "vboxDaftarSemuaTugas"));
        assertEquals(5, rows.size());
        assertTrue(rows.get(0).contains("Lewat|") && rows.get(0).contains("Terlambat"), rows.get(0));
        assertTrue(rows.get(1).contains("Kirim hari ini|") && rows.get(1).contains("Hari ini"), rows.get(1));
        assertTrue(rows.get(2).contains("Kirim besok|") && rows.get(2).contains("Besok"), rows.get(2));
        assertTrue(rows.get(3).contains("Lusa lagi|" + today.plusDays(9).getDayOfMonth() + " "), rows.get(3));
        assertTrue(rows.get(4).contains("Tanpa tanggal|"), rows.get(4));
        String page = fx(() -> all(s.root()).map(n -> n instanceof Labeled l ? l.getText() : "").toList().toString());
        assertTrue(page.contains("Deadline terdekat") && !page.contains("Tugas aktif terbaru"), "keterangan kartu");
    }

    @Test
    void clickingARowOpensTheEditForm() throws Exception {
        task("Revisi logo", today.plusDays(1), true);
        Screen s = fx(() -> load("todolist"));
        for (String list : List.of("vboxDaftarSemuaTugas", "vboxRingkasanPrioritas")) {
            Node row = fx(() -> s.<VBox>node(list).lookup(".list-row"));
            assertTrue(fx(row::isFocusTraversable), "baris bisa dijangkau tanpa mouse");
            Platform.runLater(() -> click(row));
            waitFor("form edit", () -> Window.getWindows().stream().anyMatch(w -> w.isShowing()
                    && w.getScene().lookup("#judulEditField") instanceof TextInputControl t && "Revisi logo".equals(t.getText())));
            fx(() -> { List.copyOf(Window.getWindows()).forEach(Window::hide); return null; });
        }
    }

    @Test
    void clickingADateShowsItsTasks() throws Exception {
        LocalDate day = today.withDayOfMonth(15);
        task("Pas tanggal 15", day, false);
        task("Bulan depan", day.plusMonths(1), false);
        Screen s = fx(() -> load("todolist"));
        fx(() -> { click(day(s, 15)); return null; });

        List<String> rows = fx(() -> rows(s, "vboxDaftarSemuaTugas"));
        assertEquals(1, rows.size());
        assertTrue(rows.get(0).contains("Pas tanggal 15"));

        fx(() -> { click(day(s, 16)); return null; });
        assertEquals(0, fx(() -> rows(s, "vboxDaftarSemuaTugas")).size());
        assertTrue(fx(() -> text(s.node("vboxDaftarSemuaTugas"))).contains("Tidak ada deadline"));
        fx(() -> {
            all(s.node("vboxDaftarSemuaTugas")).filter(Hyperlink.class::isInstance).map(Hyperlink.class::cast).findFirst().orElseThrow().fire();
            return null;
        });
        assertEquals(2, fx(() -> rows(s, "vboxDaftarSemuaTugas")).size(), "kembali ke semua tugas");
    }

    private static Node day(Screen s, int number) {
        return s.<GridPane>node("calenderGrid").getChildren().stream()
                .filter(n -> n.getStyleClass().contains("cal-day") && text(n).startsWith(number + "|")).findFirst().orElseThrow();
    }

    @Test
    void newAccountsSeeTheirFirstSteps() throws Exception {
        Screen s = fx(() -> load("todolist"));
        List<String> steps = fx(() -> all(s.node("vboxDaftarSemuaTugas")).filter(Button.class::isInstance)
                .map(n -> ((Button) n).getText()).toList());
        assertEquals(List.of("Tempel brief klien", "Tambah proyek"), steps);

        // Setelah ada data, langkah pertama hilang dan daftarnya tidak lagi pudar.
        sql("INSERT INTO kategori (nama_kategori, user_id) VALUES ('Kopi Senja', 1)");
        task("Logo", today, true);
        fx(() -> { s.<ToDoListController>controller().refreshAllSummariesAndCalendar(); return null; });
        for (String list : List.of("vboxDaftarSemuaTugas", "vboxRingkasanPrioritas", "vboxRingkasanKategori")) {
            assertEquals(1, fx(() -> rows(s, list)).size(), list);
            assertEquals(1.0, fx(() -> s.<VBox>node(list).getOpacity()), list);
        }
    }

    @Test
    void theCalendarNamesTheMonthInIndonesian() throws Exception {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            String title = fx(() -> load("todolist").<Labeled>node("lblMnthYrCal").getText());
            assertEquals(YearMonth.now().format(DateTimeFormatter.ofPattern("MMMM yyyy", new Locale("id", "ID"))), title);
        } finally {
            Locale.setDefault(original);
        }
    }
}
