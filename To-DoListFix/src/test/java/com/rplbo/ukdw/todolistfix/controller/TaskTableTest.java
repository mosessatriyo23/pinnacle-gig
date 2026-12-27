package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Tabel Semua Tugas: judul terbaca, proyek terlihat, dan tugas terlambat diberi tanda tertulis. */
class TaskTableTest {

    @TempDir
    Path tmp;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        LocalDate today = LocalDate.now();
        sql("INSERT INTO kategori (id, nama_kategori, user_id) VALUES (5, 'Website Katalog Batik Lestari', 1)");
        sql("INSERT INTO task (judul, deskripsi, idUser, kategori_id, prioritas, deadline, progress) VALUES "
                + "('Terlewat', 'Catatan panjang', 1, 5, 1, '" + today.minusDays(1) + "T00:00', 'Belum Selesai'),"
                + "('Sekarang', '', 1, NULL, 0, '" + today + "T23:59', 'Belum Selesai'),"
                + "('Nanti', '', 1, NULL, 0, '" + today.plusDays(1) + "T23:59', 'Belum Selesai'),"
                + "('Dulu', '', 1, NULL, 0, '" + today.minusDays(9) + "T23:59', 'Selesai')");
    }

    @AfterEach
    void tearDown() {
        SessionHelper.setCurrentUser(-1);
    }

    private static List<String> rows(Screen s) {
        s.root().applyCss();
        s.root().layout();
        return s.root().lookupAll(".table-row-cell").stream().map(DashboardTest::text).filter(t -> !t.isEmpty()).toList();
    }

    @Test
    void lateAndTodayAreMarkedInWords() throws Exception {
        Screen s = fx(() -> load("semuatugas"));
        List<String> rows = fx(() -> rows(s));
        assertEquals(3, rows.size(), rows.toString());
        assertTrue(rows.get(0).contains("Terlewat|") && rows.get(0).contains("Terlambat|"), rows.get(0));
        assertTrue(rows.get(0).contains("Website Katalog Batik Lestari|"), "kolom Proyek: " + rows.get(0));
        assertTrue(rows.get(1).contains("Sekarang|") && rows.get(1).contains("Hari ini|"), rows.get(1));
        assertFalse(rows.get(2).contains("Terlambat") || rows.get(2).contains("Hari ini"), rows.get(2));

        List<String> archive = fx(() -> { s.<ToggleButton>node("btnArsip").fire(); return rows(s); });
        assertTrue(archive.get(0).contains("Dulu|") && !archive.get(0).contains("Terlambat"), "tugas selesai tidak terlambat");
    }

    @Test
    void columnsLeaveRoomForTheTitle() throws Exception {
        Screen s = fx(() -> load("semuatugas"));
        TableView<Task> table = s.node("tabell");
        List<String> headers = fx(() -> table.getVisibleLeafColumns().stream().map(TableColumn::getText).toList());
        assertTrue(headers.containsAll(List.of("PROYEK", "PRIORITAS")) && !headers.contains("STATUS"), headers.toString());
        double narrow = fx(() -> { rows(s); return s.<TableColumn<?, ?>>node("judulTugas").getWidth(); });
        assertTrue(narrow >= 180, "lebar judul di 1093 px (sebelumnya 135): " + narrow);

        Screen wide = fx(() -> load("semuatugas", 1536, 816));
        assertTrue(fx(() -> { rows(wide); return wide.<TableColumn<?, ?>>node("deskripsi").isVisible(); }), "deskripsi tampil bila cukup lebar");
    }

    @Test
    void shortenedTextHasATooltip() throws Exception {
        Screen s = fx(() -> load("semuatugas"));
        fx(() -> {
            rows(s);
            List<String> tooltips = s.root().lookupAll(".table-cell").stream().filter(n -> n instanceof TableCell<?, ?> c && c.getTooltip() != null)
                    .map(n -> ((TableCell<?, ?>) n).getTooltip().getText()).toList();
            assertTrue(tooltips.contains("Terlewat\nCatatan panjang"), tooltips.toString());
            assertTrue(tooltips.contains("Website Katalog Batik Lestari"), tooltips.toString());
            return null;
        });
    }

    @Test
    void theDeadlineIsNeverCutOff() throws Exception {
        sql("INSERT INTO task (judul, idUser, prioritas, deadline, progress) VALUES ('Rapat', 1, 1, '"
                + LocalDate.now().getYear() + "-12-30T17:00', 'Belum Selesai')");
        for (String screen : List.of("semuatugas", "prioritas")) {
            Screen s = fx(() -> load(screen));
            List<String> cut = fx(() -> {
                assertTrue(String.join("", rows(s)).contains("30 Des"), screen);
                return s.root().lookupAll(".deadline-cell").stream().flatMap(n -> cutOffTexts(n).stream()).toList();
            });
            assertEquals(List.of(), cut, screen);
        }
    }
}
