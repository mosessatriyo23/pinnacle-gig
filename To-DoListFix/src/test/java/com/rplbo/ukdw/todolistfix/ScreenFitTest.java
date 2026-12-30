package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.controller.ProjectController;
import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.geometry.Orientation;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.fx;
import static com.rplbo.ukdw.todolistfix.FxTestSupport.sql;
import static org.junit.jupiter.api.Assertions.*;

/** N-08: semua tombol dan kolom isian terjangkau pada laptop 1366x768 skala 125% (area kerja 1093x576). */
class ScreenFitTest {

    private static final List<String> SHELL_SCREENS = List.of("todolist", "agent", "reviewplan", "semuatugas",
            "prioritas", "kategori", "kategori#btnDaftar", "proyek", "activitylog", "pengaturan", "pengaturan#tabAi", "pengaturan#tabMail", "pengaturan#tabData", "tambahtugas");
    private static final List<String> WINDOW_SCREENS = List.of("login", "register", "edittugas", "formkategori",
            "pengaturanai", "pengaturangmail");
    private static final double[][] SIZES = {{1093, 576}, {1536, 816}};

    @TempDir Path dir;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.requireToolkit();
        FxTestSupport.useTemporaryDatabase(dir);
    }

    @Test
    void everythingIsReachableForAnEmptyAccount() throws Exception {
        assertEverythingFits();
    }

    @Test
    void everythingIsReachableForAFullAccount() throws Exception {
        fillAccount();
        assertEverythingFits();
    }

    /** Kartu yang dipindah ke dalam area gulir tetap mendapat akses keyboard dari ShellChrome. */
    @Test
    void contentInsideTheScrollAreaKeepsKeyboardAccess() throws Exception {
        assertTrue(fx(() -> FxTestSupport.load("todolist").<Node>node("lblPrevMnth").isFocusTraversable()));
    }

    /** Teks tetap di layar tidak boleh terpotong menjadi "…". Isi tabel dan daftar punya tooltip, jadi tidak dihitung. */
    @Test
    void fixedTextIsNeverCutOff() throws Exception {
        List<String> cut = new ArrayList<>(cutOffTexts());
        sql("INSERT INTO kategori (id, nama_kategori, user_id) VALUES (99, 'Logo', 1)");
        cut.addAll(cutOffTexts());
        fillAccount();
        cut.addAll(cutOffTexts());
        assertEquals(List.of(), cut);
    }

    private static List<String> cutOffTexts() throws Exception {
        List<String> cut = new ArrayList<>();
        for (double[] size : SIZES) {
            for (String name : SHELL_SCREENS) {
                // Nama proyek dan judul buatan pengguna boleh dipotong; yang diperiksa hanya teks aplikasi.
                fx(() -> cut.addAll(FxTestSupport.cutOffTexts(FxTestSupport.load(name, size[0], size[1]).root()).stream()
                        .filter(t -> !t.contains("yang cukup panjang")).toList()));
            }
        }
        return cut;
    }

    private static void fillAccount() throws Exception {
        for (int i = 1; i <= 8; i++) {
            sql("INSERT INTO kategori (id, nama_kategori, user_id, fee) VALUES (" + i + ", 'Proyek dengan nama yang cukup panjang " + i + "', 1, 1500000)");
        }
        for (int i = 1; i <= 12; i++) {
            sql("INSERT INTO task (judul, deskripsi, prioritas, deadline, idUser, kategori_id) VALUES ('Judul tugas yang cukup panjang nomor " + i
                    + "', 'Keterangan', " + (i % 2) + ", '" + LocalDate.now().plusDays(i) + "T17:00', 1, " + (1 + i % 8) + ")");
        }
        sql("UPDATE kategori SET deskripsi = 'Keterangan', client_name = 'Klien dengan nama yang cukup panjang', revisi_kuota = 2, revisi_terpakai = 2, "
                + "client_email = 'alamat@contoh.com', client_whatsapp = '0812-3456-7890' WHERE id = 1");
        fx(() -> { ProjectController.open(1); return null; });
        sql("INSERT INTO task (judul, prioritas, deadline, idUser) VALUES ('Tugas terlambat', 0, '" + LocalDate.now().minusDays(2) + "T17:00', 1)");
    }

    private void assertEverythingFits() throws Exception {
        List<String> problems = new ArrayList<>();
        for (double[] size : SIZES) {
            for (String name : SHELL_SCREENS) {
                fx(() -> {
                    Screen screen = FxTestSupport.load(name, size[0], size[1]);
                    collectUnreachable(name + " " + (int) size[0] + "x" + (int) size[1], screen.root(), size[0], size[1], problems);
                    return null;
                });
            }
        }
        // Layar yang ukurannya mengikuti isi: tidak boleh lebih tinggi dari area kerja, dan isinya harus muat.
        for (String name : WINDOW_SCREENS) {
            fx(() -> {
                Region probe = (Region) FxTestSupport.load(name).root();
                // Seperti Scene: tinggi teks yang melipat dihitung dari lebar jendelanya.
                double width = probe.prefWidth(-1), height = probe.prefHeight(probe.getContentBias() == Orientation.HORIZONTAL ? width : -1);
                if (height > 576) problems.add(name + " tingginya " + height);
                collectUnreachable(name, FxTestSupport.load(name, width, height).root(), width, height, problems);
                return null;
            });
        }
        assertEquals(List.of(), problems);
    }

    private static void collectUnreachable(String screen, Parent root, double width, double height, List<String> problems) {
        Region region = (Region) root;
        if (region.minWidth(-1) > width) problems.add(screen + " butuh lebar " + region.minWidth(-1));
        if (region.minHeight(width) > height) problems.add(screen + " butuh tinggi " + region.minHeight(width));
        visit(screen, root, false, width, height, problems);
    }

    private static void visit(String screen, Node node, boolean scrolls, double width, double height, List<String> problems) {
        if (!node.isVisible() || !node.isManaged()) return;
        boolean interactive = node instanceof ButtonBase || node instanceof TextInputControl || node instanceof ComboBoxBase
                || node.getOnMouseClicked() != null;
        if (interactive) {
            Bounds b = node.localToScene(node.getLayoutBounds());
            boolean fitsWidth = b.getMinX() >= -0.5 && b.getMaxX() <= width + 0.5;
            boolean fitsHeight = scrolls || (b.getMinY() >= -0.5 && b.getMaxY() <= height + 0.5);
            if (!fitsWidth || !fitsHeight) {
                problems.add(screen + ": " + node.getClass().getSimpleName() + " " + node.getId() + " di luar layar ("
                        + (int) b.getMinX() + ".." + (int) b.getMaxX() + ", " + (int) b.getMinY() + ".." + (int) b.getMaxY() + ")");
            }
        }
        boolean inner = scrolls || (node instanceof ScrollPane sp && sp.getVbarPolicy() != ScrollPane.ScrollBarPolicy.NEVER);
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) visit(screen, child, inner, width, height, problems);
        }
    }
}
