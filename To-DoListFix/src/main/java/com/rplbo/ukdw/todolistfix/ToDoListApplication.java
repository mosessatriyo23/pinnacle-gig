package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.controller.AgentSession;
import com.rplbo.ukdw.todolistfix.controller.SearchableController;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;

import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.io.InputStream;
import java.net.URL;
import java.util.List;

public class ToDoListApplication extends Application {
    private static Stage primaryStage;
    private static double xOffset = 0;
    private static double yOffset = 0;
    public static final String FXML_PATH_PREFIX = "/com/rplbo/ukdw/todolistfix/";

    @Override
    public void start(Stage stage) throws IOException {
        Platform.setImplicitExit(false);
        stage.initStyle(StageStyle.UNDECORATED);

        try (InputStream iconStream = ToDoListApplication.class.getResourceAsStream("/icons/app_logo.png")) {
            if (iconStream != null) {
                Image appIcon = new Image(iconStream);
                if (appIcon.isError()) {
                    System.err.println("Error ikon utama: " + (appIcon.getException() != null ? appIcon.getException().getMessage() : "Unknown"));
                } else {
                    stage.getIcons().add(appIcon);
                }
            } else {
                System.err.println("Resource ikon utama tidak ditemukan: /icons/app_logo.png");
            }
        } catch (Exception e) {
            System.err.println("Exception ikon utama: " + e.getMessage());
        }

        if (!acquireSingleInstanceLock()) {
            System.out.println("[ToDoListApplication] Instance lain sudah berjalan, keluar.");
            DialogUtil.showWarning("Pinnacle Gig sudah berjalan",
                    "Aplikasi sudah terbuka. Cek taskbar untuk membukanya kembali.");
            Platform.exit();
            return;
        }

        primaryStage = stage;
        installWindowSizing(primaryStage);
        DatabaseUtil.initializeDatabase();
        int savedUserId = SessionHelper.restoreRememberedUser();
        Parent root;
        String initialFxmlBaseName;

        if (savedUserId != -1) {
            primaryStage.setTitle("Pinnacle");
            initialFxmlBaseName = "todolist";
        } else {
            primaryStage.setTitle("Pinnacle - Login");
            initialFxmlBaseName = "login";
        }

        root = loadFXML(initialFxmlBaseName);
        primaryStage.setScene(new Scene(root));
        primaryStage.show();

        if (primaryStage.getStyle() == StageStyle.UNDECORATED && root != null) {
            makeDraggable(root, primaryStage);
        }

        // Alt+F4 / tutup dari taskbar = keluar dari aplikasi (bukan sekadar menyembunyikan jendela).
        primaryStage.setOnCloseRequest(event -> {
            event.consume();
            requestExit();
        });
    }

    /** Satu-satunya jalan keluar dari aplikasi. Minta konfirmasi bila agen masih bekerja. */
    public static void requestExit() {
        if (AgentSession.isRunning() && !DialogUtil.showConfirm("Agen masih berjalan",
                "Menutup aplikasi akan menghentikan agen yang sedang menyusun rencana. Tetap keluar?")) {
            return;
        }
        if (AgentSession.isExecuting() && !DialogUtil.showConfirm("Rencana sedang dijalankan",
                "Menutup aplikasi sekarang bisa membuat rencana tidak selesai dijalankan. Tetap keluar?")) {
            return;
        }
        AgentSession.clear();
        Platform.exit();
    }

    @Override
    public void stop() {
        releaseSingleInstanceLock();
    }

    // ---- satu instance ----------------------------------------------------------------------

    private static FileChannel lockChannel;
    private static FileLock instanceLock;

    /** Kunci file di samping database: dua jendela yang menulis ke database yang sama dicegah. */
    private static boolean acquireSingleInstanceLock() {
        try {
            Path lockFile = DatabaseUtil.lockFile();
            Files.createDirectories(lockFile.toAbsolutePath().getParent());
            lockChannel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            instanceLock = lockChannel.tryLock();
            if (instanceLock == null) {
                lockChannel.close();
                lockChannel = null;
                return false;
            }
            return true;
        } catch (Exception e) {
            // Kunci gagal dibuat (mis. folder hanya-baca): jangan halangi aplikasi berjalan.
            System.err.println("Kunci satu instance tidak bisa dibuat: " + e.getMessage());
            return true;
        }
    }

    private static void releaseSingleInstanceLock() {
        try {
            if (instanceLock != null) instanceLock.release();
            if (lockChannel != null) lockChannel.close();
        } catch (IOException ignored) {
            // proses berakhir; OS melepas kuncinya
        }
    }

    public static <T> void navigateToViewAndPassQuery(
            String fxmlFileNameWithExtension,
            String title,
            boolean isResizable,
            String searchQuery,
            Class<T> expectedControllerClass
    ) throws IOException {

        String fxmlPath = FXML_PATH_PREFIX + fxmlFileNameWithExtension;
        URL fxmlUrl = ToDoListApplication.class.getResource(fxmlPath);
        if (fxmlUrl == null) {
            System.err.println("navigateToViewAndPassQuery: FXML file not found at " + fxmlPath);
            throw new IOException("FXML file not found: " + fxmlPath);
        }
        System.out.println("[ToDoListApplication] Navigating to: " + fxmlUrl.toExternalForm());

        FXMLLoader loader = new FXMLLoader(fxmlUrl);
        Parent root = loader.load();
        Object controller = loader.getController();

        if (expectedControllerClass.isInstance(controller) && controller instanceof SearchableController) {
            ((SearchableController) controller).initializeWithSearchQuery(searchQuery);
            System.out.println("Query '" + searchQuery + "' diteruskan ke controller " + controller.getClass().getSimpleName());
        } else {
            System.err.println("Peringatan: Controller untuk " + fxmlFileNameWithExtension +
                    " (" + (controller != null ? controller.getClass().getName() : "null") + ")" +
                    " bukan instance dari " + expectedControllerClass.getName() +
                    " atau tidak mengimplementasikan SearchableController.");
        }

        if (primaryStage == null) { return; }
        primaryStage.getScene().setRoot(root);

        if (primaryStage.getStyle() == StageStyle.UNDECORATED && root != null) {
            makeDraggable(root, primaryStage);
        }
        if (title != null) primaryStage.setTitle(title);
    }

    /** Layar aplikasi (root ber-styleClass "app-shell") mengisi seluruh area kerja layar;
     *  layar lain (login, register) tetap seukuran isinya dan berada di tengah. */
    private static void installWindowSizing(Stage stage) {
        // Ukuran diatur sendiri; jangan bolak-balik setResizable tiap ganti layar,
        // karena di Windows hal itu bisa membuat jendela undecorated meluber dari layar.
        stage.setResizable(false);
        stage.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene == null) return;
            scene.rootProperty().addListener((o, oldRoot, root) -> {
                applyWindowSize(stage, root);
                ShellChrome.decorate(root, stage);
            });
            applyWindowSize(stage, scene.getRoot());
            ShellChrome.decorate(scene.getRoot(), stage);
        });
        // Penjaga: kalau jendela full size bergeser/membesar (mis. setelah dialog modal
        // ditutup), kembalikan ke area kerja layar.
        javafx.beans.InvalidationListener guard = obs -> {
            if (fixingBounds || stage.getScene() == null || !isFullSizeRoot(stage.getScene().getRoot())) return;
            Rectangle2D area = currentScreen(stage).getVisualBounds();
            if (!matches(stage, area)) {
                fixingBounds = true;
                Platform.runLater(() -> {
                    fixingBounds = false;
                    if (stage.getScene() != null) applyWindowSize(stage, stage.getScene().getRoot());
                });
            }
        };
        stage.xProperty().addListener(guard);
        stage.yProperty().addListener(guard);
        stage.widthProperty().addListener(guard);
        stage.heightProperty().addListener(guard);
        stage.focusedProperty().addListener(guard);
    }

    private static boolean fixingBounds = false;

    private static boolean matches(Stage stage, Rectangle2D area) {
        return Math.abs(stage.getX() - area.getMinX()) < 1 && Math.abs(stage.getY() - area.getMinY()) < 1
                && Math.abs(stage.getWidth() - area.getWidth()) < 1 && Math.abs(stage.getHeight() - area.getHeight()) < 1;
    }

    private static boolean isFullSizeRoot(Parent root) {
        return root != null && root.getStyleClass().contains("app-shell");
    }

    private static void applyWindowSize(Stage stage, Parent root) {
        if (isFullSizeRoot(root)) {
            Rectangle2D area = currentScreen(stage).getVisualBounds();
            stage.setX(area.getMinX());
            stage.setY(area.getMinY());
            stage.setWidth(area.getWidth());
            stage.setHeight(area.getHeight());
        } else {
            stage.sizeToScene();
            Platform.runLater(stage::centerOnScreen);
        }
    }

    // Catatan: jangan pasang Scene baru pada jendela utama (stage.setScene(new Scene(..))).
    // Di Windows dengan skala layar 125%, Scene baru itu mendapat ukuran piksel fisik
    // sehingga isinya meluber. Ganti root-nya saja: stage.getScene().setRoot(root).
    private static Screen currentScreen(Stage stage) {
        if (stage.isShowing() && !Double.isNaN(stage.getX())) {
            List<Screen> screens = Screen.getScreensForRectangle(
                    stage.getX(), stage.getY(), Math.max(1, stage.getWidth()), Math.max(1, stage.getHeight()));
            if (!screens.isEmpty()) return screens.get(0);
        }
        return Screen.getPrimary();
    }

    private static void makeDraggable(Parent rootNode, Stage stage) {
        rootNode.setOnMousePressed(event -> {
            xOffset = event.getSceneX();
            yOffset = event.getSceneY();
        });
        rootNode.setOnMouseDragged(event -> {
            if (isFullSizeRoot(rootNode)) return;
            stage.setX(event.getScreenX() - xOffset);
            stage.setY(event.getScreenY() - yOffset);
        });
    }

    private static Parent loadFXML(String fxmlBaseName) throws IOException {
        String fullPath = FXML_PATH_PREFIX + fxmlBaseName + ".fxml";
        System.out.println("[ToDoListApplication] loadFXML: Mencoba memuat FXML dari path: " + fullPath);

        URL fxmlLocation = ToDoListApplication.class.getResource(fullPath);
        if (fxmlLocation == null) {
            System.err.println("FATAL: File FXML tidak ditemukan pada path (loadFXML): " + fullPath);
            throw new IOException("File FXML tidak ditemukan pada path: " + fullPath);
        }
        FXMLLoader fxmlLoader = new FXMLLoader(fxmlLocation);
        return fxmlLoader.load();
    }

    public static void setRoot(String fxmlBaseName, String title, boolean isResizable) throws IOException {
        System.out.println("[ToDoListApplication] setRoot dipanggil untuk: " + fxmlBaseName);
        Parent root = loadFXML(fxmlBaseName);

        if (primaryStage == null) {
            System.err.println("Error di setRoot: primaryStage adalah null.");
            return;
        }
        if (primaryStage.getScene() == null) {
            primaryStage.setScene(new Scene(root));
        } else {
            primaryStage.getScene().setRoot(root);
        }

        if (primaryStage.getStyle() == StageStyle.UNDECORATED && root != null) {
            makeDraggable(root, primaryStage);
        }
        if (title != null) primaryStage.setTitle(title);
    }

    public static void openViewWithModal(String fxmlBaseName, boolean isResizeable) throws IOException {
        Stage modalStage = new Stage();
        modalStage.initStyle(StageStyle.UNDECORATED);
        try (InputStream iconStream = ToDoListApplication.class.getResourceAsStream("/icons/app_logo.png")) {
            if (iconStream != null) {
                Image appIcon = new Image(iconStream);
                if (!appIcon.isError()) modalStage.getIcons().add(appIcon);
            }
        } catch (Exception e) { System.err.println("Exception ikon modal: " + e.getMessage()); }

        Parent root = loadFXML(fxmlBaseName);
        modalStage.setScene(new Scene(root));
        if (modalStage.getStyle() == StageStyle.UNDECORATED && root != null) {
            makeDraggable(root, modalStage);
        }
        modalStage.sizeToScene();
        modalStage.setResizable(isResizeable);
        modalStage.initOwner(primaryStage);
        modalStage.initModality(Modality.WINDOW_MODAL);
        modalStage.showAndWait();
    }

    public static Stage getPrimaryStage() {
        return primaryStage;
    }

    public static void main(String[] args) {
        launch(args);
        // Pastikan JVM berakhir walaupun masih ada thread latar (mis. agen) yang berjalan.
        System.exit(0);
    }
}
