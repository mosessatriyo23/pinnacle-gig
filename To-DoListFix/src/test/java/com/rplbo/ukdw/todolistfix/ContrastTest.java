package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.controller.ProjectController;
import com.rplbo.ukdw.todolistfix.controller.AgentScreens;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.Theme;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * N-11: kontras dihitung dengan rumus WCAG 2.1 terhadap piksel latar yang benar-benar digambar, di semua layar.
 * Kontrol yang nonaktif dikecualikan, sesuai WCAG.
 */
class ContrastTest {

    private static final double NORMAL_TEXT = 4.5, LARGE_TEXT = 3, LINE = 3;
    private static final String STYLES = ToDoListApplication.class.getResource("/com/rplbo/ukdw/css/styles.css").toExternalForm();
    private static final PseudoClass FOCUSED = PseudoClass.getPseudoClass("focused");
    private static final List<String> SHELL = List.of("todolist", "agent", "reviewplan", "semuatugas", "prioritas",
            "kategori", "kategori#btnDaftar", "proyek", "activitylog", "pengaturan", "pengaturan#tabAi", "pengaturan#tabMail", "pengaturan#tabData", "tambahtugas");
    private static final List<String> WINDOWS = List.of("login", "register", "edittugas", "formkategori", "pengaturanai", "pengaturangmail");

    @TempDir
    Path tmp;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
    }

    @AfterEach
    void tearDown() {
        AgentScreens.clear();
        SessionHelper.setCurrentUser(-1);
    }

    @Test
    void theFormulaMatchesWcag() {
        assertEquals(21, ratio(Color.BLACK, Color.WHITE), 0.01);
        assertEquals(2.56, ratio(Color.web("#94A3B8"), Color.WHITE), 0.01);
        assertEquals(3.77, ratio(Color.web("#059669"), Color.WHITE), 0.01);
    }

    @Test
    void allTextIsReadable() throws Exception {
        assertEquals(Set.of(), onEveryScreen(ContrastTest::checkText));
    }

    @Test
    void allTextIsReadableInLightMode() throws Exception {
        fx(() -> { Theme.use(true); return null; });
        assertEquals(Set.of(), onEveryScreen(ContrastTest::checkText));
    }

    @Test
    void theFocusLineIsVisibleInLightMode() throws Exception {
        fx(() -> { Theme.use(true); return null; });
        assertEquals(Set.of(), onEveryScreen(ContrastTest::checkFocus));
    }

    @Test
    void theFocusLineIsVisibleOnEveryControl() throws Exception {
        assertEquals(Set.of(), onEveryScreen(ContrastTest::checkFocus));
    }

    /** Akun kosong, akun terisi, lalu layar agen saat meninjau, menolak, dan sesudah rencana dijalankan. */
    private Set<String> onEveryScreen(BiConsumer<Parent, Set<String>> check) throws Exception {
        Set<String> problems = new TreeSet<>();
        visit(SHELL, check, problems);
        for (String name : WINDOWS) {
            fx(() -> {
                Region probe = (Region) load(name).root();
                check.accept(load(name, probe.prefWidth(-1), probe.prefHeight(-1)).root(), problems);
                return null;
            });
        }
        fx(() -> {
            for (String kind : List.of("success", "warning", "error", "confirm")) check.accept(messageDialog(kind), problems);
            check.accept(pinDialog(), problems);
            return null;
        });
        LocalDate today = LocalDate.now();
        sql("INSERT INTO kategori (id, nama_kategori, user_id, client_name, fee, revisi_kuota, revisi_terpakai) VALUES (1, 'Batik Larasati', 1, 'Larasati', 1500000, 1, 1), "
                + "(2, 'Logo', 1, NULL, NULL, NULL, NULL)");
        sql("UPDATE kategori SET status = 'Selesai' WHERE id = 2");
        fx(() -> { ProjectController.open(1); return null; });
        sql("INSERT INTO task (id, judul, deskripsi, prioritas, deadline, idUser, kategori_id, estimasi_jam, progress) VALUES "
                + "(1, 'Terlambat', 'Isi', 1, '" + today.minusDays(1) + "T23:59', 1, 1, 45, 'Belum Selesai'), "
                + "(2, 'Hari ini', 'Isi', 0, '" + today + "T23:59', 1, 1, 3, 'Belum Selesai'), "
                + "(3, 'Nanti', 'Isi', 0, '" + today.plusDays(3) + "T23:59', 1, NULL, 3, 'Belum Selesai')");
        visit(List.of("todolist", "semuatugas", "prioritas", "kategori"), check, problems);
        AgentScreens.showPlan(tmp);
        visit(List.of("agent", "reviewplan"), check, problems);
        fillQuotationProfile();
        visit(List.of("reviewplan", "pengaturan"), check, problems);
        AgentScreens.rejectFirstAndRun();
        visit(List.of("reviewplan", "activitylog"), check, problems);
        return problems;
    }

    private static Parent messageDialog(String kind) throws Exception {
        Parent root = load("customdialog", 420, 320).root();
        root.getScene().getStylesheets().add(STYLES); // seperti DialogUtil
        root.applyCss();
        Node card = root.lookup(".dialog-card");
        card.setScaleX(1); // animasi munculnya belum selesai
        card.setScaleY(1);
        Label icon = (Label) root.lookup(".dialog-icon");
        icon.setText("!");
        icon.getStyleClass().add("dialog-" + kind);
        ((Label) root.lookup(".dialog-title")).setText("Hapus tugas?");
        ((Label) root.lookup(".dialog-message")).setText("Tugas ini dihapus.");
        Node cancel = root.lookup("#btnCancel");
        cancel.setVisible(true);
        cancel.setManaged(true);
        root.applyCss();
        root.layout();
        return root;
    }

    /** Susunan yang sama dengan dialog PIN dan edit usulan di ReviewPlanController. */
    private static Parent pinDialog() {
        DialogPane pane = new DialogPane();
        pane.getStylesheets().add(STYLES);
        pane.getStyleClass().add("pin-dialog");
        PasswordField pin = new PasswordField();
        pin.setPromptText("PIN 6 digit");
        pane.setContent(new VBox(pin));
        VBox.setMargin(pin, new Insets(12));
        ButtonType delete = new ButtonType("Hapus permanen", ButtonBar.ButtonData.OTHER);
        pane.getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK, delete);
        pane.lookupButton(delete).getStyleClass().add("btn-danger");
        Theme.apply(pane);
        new Scene(pane, 420, 200);
        pane.applyCss();
        pane.layout();
        return pane;
    }

    private static void visit(List<String> screens, BiConsumer<Parent, Set<String>> check, Set<String> problems) throws Exception {
        for (String name : screens) {
            fx(() -> {
                Set<String> found = new TreeSet<>();
                check.accept(load(name, 1093, 1600).root(), found); // tinggi, supaya tidak ada yang tergulir keluar
                found.forEach(p -> problems.add(name + ": " + p));
                return null;
            });
        }
    }

    // ------------------------------------------------------------------ teks

    private static void checkText(Parent root, Set<String> problems) {
        List<Text> texts = new ArrayList<>();
        List<Double> opacities = new ArrayList<>();
        collectText(root, 1, texts, opacities);
        List<Double> own = texts.stream().map(Node::getOpacity).toList();
        texts.forEach(t -> t.setOpacity(0));
        PixelReader background = root.getScene().snapshot(null).getPixelReader();
        double width = root.getScene().getWidth(), height = root.getScene().getHeight();
        for (int i = 0; i < texts.size(); i++) {
            Text t = texts.get(i);
            t.setOpacity(own.get(i));
            if (!(t.getFill() instanceof Color fill)) continue;
            Bounds b = t.localToScene(t.getBoundsInLocal());
            double worst = Double.MAX_VALUE;
            for (double[] at : new double[][]{{0, 0.5}, {0.5, 0}, {0.5, 0.5}, {0.5, 1}, {1, 0.5}}) {
                double x = b.getMinX() + at[0] * b.getWidth(), y = b.getMinY() + at[1] * b.getHeight();
                if (x < 0 || y < 0 || x >= width || y >= height) continue;
                Color behind = background.getColor((int) x, (int) y);
                worst = Math.min(worst, ratio(behind.interpolate(new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 1),
                        fill.getOpacity() * opacities.get(i)), behind));
            }
            Font font = t.getFont();
            boolean large = font.getSize() >= 24 || (font.getSize() >= 18.66 && font.getStyle().contains("Bold"));
            if (worst < (large ? LARGE_TEXT : NORMAL_TEXT)) {
                problems.add(String.format(Locale.US, "%.2f \"%s\"", worst, t.getText().replaceAll("\\d{2}:\\d{2}(:\\d{2})?", "00:00")));
            }
        }
    }

    private static void collectText(Node node, double opacity, List<Text> texts, List<Double> opacities) {
        if (!node.isVisible() || node.isDisabled()) return;
        double effective = opacity * node.getOpacity();
        if (node instanceof Text t && t.getText() != null && !t.getText().isBlank()) {
            texts.add(t);
            opacities.add(effective);
        }
        if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(c -> collectText(c, effective, texts, opacities));
    }

    // ------------------------------------------------------------------ garis fokus

    /** Garis yang muncul saat fokus harus mengelilingi kontrol dan kontras dengan piksel yang tadinya ada di sana. */
    private static void checkFocus(Parent root, Set<String> problems) {
        List<Node> controls = new ArrayList<>();
        collectFocusable(root, controls);
        assertFalse(controls.isEmpty());
        for (Node node : controls) {
            Bounds b = node.localToScene(node.getLayoutBounds());
            Rectangle2D area = new Rectangle2D(Math.max(0, b.getMinX() - 6), Math.max(0, b.getMinY() - 6), b.getWidth() + 12, b.getHeight() + 12);
            WritableImage before = snapshot(root, area);
            node.pseudoClassStateChanged(FOCUSED, true);
            root.applyCss();
            root.layout();
            Bounds focused = node.localToScene(node.getLayoutBounds());
            WritableImage after = snapshot(root, area);
            node.pseudoClassStateChanged(FOCUSED, false);
            root.applyCss();
            root.layout();
            int clear = 0;
            for (int y = 0; y < (int) before.getHeight(); y++) {
                for (int x = 0; x < (int) before.getWidth(); x++) {
                    Color was = before.getPixelReader().getColor(x, y), is = after.getPixelReader().getColor(x, y);
                    if (!was.equals(is) && ratio(was, is) >= LINE) clear++;
                }
            }
            String name = node.getClass().getSimpleName() + " " + node.getStyleClass() + (node.getId() == null ? "" : " #" + node.getId());
            if (clear < b.getWidth() + b.getHeight()) problems.add("garis fokus kurang jelas (" + clear + " px): " + name);
            if (Math.abs(focused.getWidth() - b.getWidth()) > 0.5 || Math.abs(focused.getHeight() - b.getHeight()) > 0.5) {
                problems.add("ukuran berubah saat fokus: " + name);
            }
        }
    }

    private static WritableImage snapshot(Parent root, Rectangle2D area) {
        SnapshotParameters p = new SnapshotParameters();
        p.setViewport(area);
        return root.snapshot(p, null);
    }

    private static void collectFocusable(Node node, List<Node> found) {
        if (!node.isVisible() || node.isDisabled()) return;
        if (node.isFocusTraversable()) found.add(node);
        if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(c -> collectFocusable(c, found));
    }

    // ------------------------------------------------------------------ rumus

    private static double ratio(Color a, Color b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(Color c) {
        return 0.2126 * linear(c.getRed()) + 0.7152 * linear(c.getGreen()) + 0.0722 * linear(c.getBlue());
    }

    private static double linear(double v) { return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); }
}
