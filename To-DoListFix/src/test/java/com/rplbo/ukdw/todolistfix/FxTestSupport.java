package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.Theme;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.Labeled;
import javafx.scene.control.ToggleButton;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.Assumptions;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Memuat layar asli (FXML + controller) tanpa menampilkan jendela. Test yang memakainya dilewati
 * bila JavaFX tidak bisa dijalankan, misalnya di CI Linux tanpa layar.
 */
public final class FxTestSupport {

    private static Boolean available;

    private FxTestSupport() {}

    public static synchronized void requireToolkit() {
        if (available == null) available = start();
        Assumptions.assumeTrue(available, "JavaFX butuh layar");
        Platform.runLater(() -> Theme.use(false)); // bukan pilihan pengguna di komputer ini
    }

    private static boolean start() {
        boolean linux = System.getProperty("os.name").toLowerCase().contains("linux");
        if (linux && System.getenv("DISPLAY") == null) return false;
        // -Dpinnacle.test.nofx=true meniru CI tanpa layar.
        if (Boolean.getBoolean("pinnacle.test.nofx")) return false;
        try {
            CompletableFuture<Void> ready = new CompletableFuture<>();
            Platform.startup(() -> ready.complete(null));
            ready.get(20, TimeUnit.SECONDS);
            Platform.setImplicitExit(false);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    public static <T> T fx(Callable<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        return result.get(20, TimeUnit.SECONDS);
    }

    /** Menunggu kondisi di FX thread, misalnya sampai pekerjaan latar selesai. */
    public static void waitFor(String what, BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + 10_000;
        while (!fx(condition::getAsBoolean)) {
            if (System.currentTimeMillis() > deadline) throw new AssertionError("Tidak tercapai: " + what);
            Thread.sleep(20);
        }
    }

    /** Layar yang dimuat dari FXML, sudah terpasang di Scene. */
    public record Screen(FXMLLoader loader, Parent root) {
        @SuppressWarnings("unchecked")
        public <T> T node(String fxId) {
            T node = (T) loader.getNamespace().get(fxId);
            if (node == null) throw new AssertionError("fx:id tidak ada: " + fxId);
            return node;
        }

        public <T> T controller() { return loader.getController(); }
    }

    /** Panggil di FX thread. */
    public static Screen load(String fxml) throws Exception {
        return load(fxml, 1093, 576);
    }

    /**
     * Memuat layar pada ukuran tertentu, lengkap dengan perlengkapan jendela utama (tombol minimize, akses keyboard).
     *
     * @param fxml nama layar, atau "layar#fx:id" untuk membukanya di salah satu tabnya
     */
    public static Screen load(String fxml, double width, double height) throws Exception {
        String[] screen = fxml.split("#");
        FXMLLoader loader = new FXMLLoader(ToDoListApplication.class.getResource(
                ToDoListApplication.FXML_PATH_PREFIX + screen[0] + ".fxml"));
        Parent root = loader.load();
        if (screen.length > 1) ((ToggleButton) loader.getNamespace().get(screen[1])).setSelected(true);
        ShellChrome.decorate(root, new Stage());
        new Scene(root, width, height);
        root.applyCss();
        root.layout();
        return new Screen(loader, root);
    }

    /** Navigasi di aplikasi mengganti isi jendela utama. Test yang berpindah halaman memakai jendelanya sendiri; null melepasnya. */
    public static void useMainWindow(Stage stage) throws Exception {
        Field field = ToDoListApplication.class.getDeclaredField("primaryStage");
        field.setAccessible(true);
        field.set(null, stage);
    }

    /** Database dan file pengaturan sementara, dengan satu pengguna (id 1) yang sudah masuk. */
    public static void useTemporaryDatabase(Path dir) throws SQLException {
        DatabaseUtil.useDatabaseUrlForTests("jdbc:sqlite:" + dir.resolve("ui.sqlite").toString().replace('\\', '/'));
        try (Connection c = DatabaseUtil.getConnection()) {
            DatabaseUtil.initializeDatabase(c);
        }
        // Pengaturan AI pengguna yang asli tidak boleh ikut terbaca atau tertimpa.
        System.setProperty("pinnacle.config", dir.resolve("config.properties").toString());
        sql("INSERT INTO users (id, username, password) VALUES (1, 'rina', 'x')");
        SessionHelper.setCurrentUser(1);
    }

    /** Profil penawaran pengguna 1, dengan pajak fiktif supaya barisnya ikut tampil. */
    public static void fillQuotationProfile() throws SQLException {
        sql("INSERT INTO quotation_profile (user_id, name, contact, bank_account, payment_terms, valid_days, tax_name, tax_percent) VALUES "
                + "(1, 'Studio Rina', 'rina@example.com', 'Bank Contoh 000-111', 'Lunas di awal', 14, 'Pajak Uji', 2.5)");
    }

    public static void sql(String statement) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            st.execute(statement);
        }
    }

    public static int count(String query) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(query)) {
            return rs.next() ? rs.getInt(1) : -1;
        }
    }

    /** Teks yang tampil terpotong menjadi "…". Isi tabel dan daftar tidak dihitung, karena punya tooltip atau diperiksa sendiri. */
    public static List<String> cutOffTexts(Node node) {
        List<String> found = new ArrayList<>();
        boolean listContent = node instanceof IndexedCell<?> && !(node.getParent() instanceof ComboBox<?>);
        if (!node.isVisible() || listContent) return found;
        if (node instanceof Labeled l && l.getText() != null) {
            for (Node child : l.getChildrenUnmodifiable()) {
                if (child instanceof Text t && !t.getText().isEmpty() && !t.getText().equals(l.getText())) {
                    found.add("\"" + t.getText() + "\" dari \"" + l.getText() + "\"");
                }
            }
        }
        if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(c -> found.addAll(cutOffTexts(c)));
        return found;
    }
}
