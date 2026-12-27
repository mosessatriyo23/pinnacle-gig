package com.rplbo.ukdw.todolistfix.util;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.controller.CustomDialogController;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.util.function.Consumer;

/** Satu-satunya cara menampilkan pesan dan konfirmasi, supaya semuanya tampil sama. */
public class DialogUtil {

    private static final String FXML = "/com/rplbo/ukdw/todolistfix/customdialog.fxml";
    private static final String CSS = "/com/rplbo/ukdw/css/styles.css";

    private DialogUtil() {}

    public static void showSuccess(String title, String message) {
        show(dialog -> dialog.setSuccess(title, message));
    }

    public static void showError(String title, String message) {
        show(dialog -> dialog.setError(title, message));
    }

    public static void showWarning(String title, String message) {
        show(dialog -> dialog.setWarning(title, message));
    }

    /** Kegagalan teknis. Rinciannya milik log; pengguna mendapat langkah berikutnya. */
    public static void showFailure(String title) {
        showError(title, "Coba lagi. Kalau masih gagal, tutup lalu buka lagi aplikasinya." + AppLog.locationHint());
    }

    /** @param action teks tombolnya, berupa kata kerja: "Jalankan", "Tandai selesai". */
    public static boolean showConfirm(String title, String message, String action) {
        return show(dialog -> dialog.setConfirm(title, message, action, false));
    }

    /** Konfirmasi untuk aksi yang tidak bisa dibatalkan: tombolnya merah dan Enter memilih Batal. */
    public static boolean showDanger(String title, String message, String action) {
        return show(dialog -> dialog.setConfirm(title, message, action, true));
    }

    private static boolean show(Consumer<CustomDialogController> content) {
        try {
            FXMLLoader loader = new FXMLLoader(DialogUtil.class.getResource(FXML));
            Parent root = loader.load();
            CustomDialogController controller = loader.getController();
            content.accept(controller);
            Stage stage = createStage(root);
            stage.setOnShown(e -> {
                centerOnOwner(stage);
                controller.focusDefaultButton();
            });
            stage.showAndWait();
            return controller.isConfirmed();
        } catch (Exception e) {
            AppLog.error("Gagal menampilkan dialog", e);
            return false;
        }
    }

    private static Stage createStage(Parent root) {
        Stage stage = new Stage();
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.initOwner(activeWindow());

        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().add(DialogUtil.class.getResource(CSS).toExternalForm());
        stage.setScene(scene);
        stage.sizeToScene();
        return stage;
    }

    /**
     * Jendela pemilik dialog: yang sedang aktif (misalnya form edit), atau jendela utama. Tanpa pemilik,
     * dialog bisa tersembunyi di belakang aplikasi. Null hanya sebelum jendela pertama tampil.
     */
    private static Window activeWindow() {
        Window top = null;
        for (Window window : Window.getWindows()) {
            if (!(window instanceof Stage) || !window.isShowing()) continue;
            if (window.isFocused()) return window;
            top = window; // yang dibuka paling akhir
        }
        Stage primary = ToDoListApplication.getPrimaryStage();
        return top != null || primary == null || !primary.isShowing() ? top : primary;
    }

    private static void centerOnOwner(Stage stage) {
        Window owner = stage.getOwner();
        if (owner == null) return;
        stage.setX(owner.getX() + (owner.getWidth() - stage.getWidth()) / 2);
        stage.setY(owner.getY() + (owner.getHeight() - stage.getHeight()) / 2);
    }
}
