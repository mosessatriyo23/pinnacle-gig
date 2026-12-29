package com.rplbo.ukdw.todolistfix.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.Browser;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.GoogleSignIn;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

/**
 * Dialog "Hubungkan Gmail": kunci dari Google Cloud milik pengguna, lalu masuk di browser. Password Google tidak
 * pernah melewati aplikasi ini, dan kuncinya tidak boleh masuk ke pesan atau log.
 */
public class GmailSettingsController {

    /** Halaman Google untuk membuat kunci yang hanya berlaku bagi akun pembuatnya: tanpa verifikasi dan tanpa masa berlaku 7 hari. */
    private static final String KEY_PAGE = "https://console.cloud.google.com/auth/overview/personal";
    private static final String API_PAGE = "https://console.cloud.google.com/apis/library/gmail.googleapis.com";
    private static final int MAX_KEY_FILE = 100_000;

    @FXML private TextField txtClientId;
    @FXML private PasswordField txtClientSecret;
    @FXML private Button btnFile;
    @FXML private Button btnConnect;
    @FXML private Label lblStatus;

    private final int userId = SessionHelper.getUserId();
    /** Percobaan yang sedang ditunggu; null bila tidak ada atau sudah dibatalkan. */
    private volatile GoogleSignIn signIn;
    private boolean connected;

    /** Menampilkan dialog dan menunggu sampai ditutup. @return true bila Gmail baru saja terhubung. */
    static boolean open(Window owner) {
        try {
            FXMLLoader loader = new FXMLLoader(ToDoListApplication.class.getResource("pengaturangmail.fxml"));
            Stage stage = new Stage(StageStyle.UNDECORATED);
            stage.setTitle("Hubungkan Gmail");
            stage.initOwner(owner);
            stage.initModality(Modality.WINDOW_MODAL);
            stage.setScene(new Scene(loader.load()));
            // Berlaku juga saat jendelanya ditutup dengan Alt+F4.
            stage.setOnHidden(e -> loader.<GmailSettingsController>getController().stopWaiting());
            stage.showAndWait();
            return loader.<GmailSettingsController>getController().connected;
        } catch (Exception e) {
            AppLog.error("Gagal membuka pengaturan Gmail", e);
            DialogUtil.showFailure("Pengaturan Gmail tidak bisa dibuka");
            return false;
        }
    }

    @FXML
    public void initialize() {
        try {
            GmailAccount account = GmailAccount.find(userId);
            if (account == null) return;
            txtClientId.setText(account.clientId());
            txtClientSecret.setText(account.clientSecret());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca akun Gmail", e);
        }
    }

    @FXML private void handleKeyPage() { Browser.open(KEY_PAGE); }
    @FXML private void handleApiPage() { Browser.open(API_PAGE); }

    @FXML
    private void handleFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Pilih file kunci dari Google");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("File JSON", "*.json"));
        File file = chooser.showOpenDialog(btnFile.getScene().getWindow());
        if (file != null) useKeyFile(file.toPath());
    }

    /** Hanya Client ID dan secret yang diambil; alamat server di dalam filenya diabaikan. */
    void useKeyFile(Path file) {
        JsonNode json;
        try {
            if (Files.size(file) > MAX_KEY_FILE) throw new IOException("File terlalu besar");
            json = new ObjectMapper().readTree(Files.readAllBytes(file));
        } catch (IOException e) {
            AppLog.error("File kunci Google tidak bisa dibaca", e);
            showStatus("File ini tidak bisa dibaca. Pilih file JSON yang diunduh dari Google.", false);
            return;
        }
        JsonNode key = json.path("installed");
        if (!key.hasNonNull("client_id") || !key.hasNonNull("client_secret")) {
            showStatus(json.has("web") ? "Kunci ini untuk aplikasi web. Buat kunci baru dengan jenis Desktop app."
                    : "File ini bukan kunci dari Google. Pilih file JSON yang diunduh setelah membuat kunci.", false);
            return;
        }
        txtClientId.setText(key.get("client_id").asText());
        txtClientSecret.setText(key.get("client_secret").asText());
        showStatus("Kunci terbaca. Lanjutkan dengan Masuk dengan Google.", true);
        btnConnect.requestFocus();
    }

    @FXML
    private void handleConnect() {
        String id = txtClientId.getText().strip(), secret = txtClientSecret.getText().strip();
        if (!id.matches("[A-Za-z0-9._-]+\\.apps\\.googleusercontent\\.com")) {
            fail("Client ID tidak sah. Client ID diakhiri .apps.googleusercontent.com.", txtClientId);
            return;
        }
        if (!secret.matches("[!-~]+")) {
            fail("Isi Client secret dari Google, tanpa spasi.", txtClientSecret);
            return;
        }
        GoogleSignIn attempt;
        try {
            attempt = new GoogleSignIn(id, secret);
        } catch (IOException e) {
            AppLog.error("Tidak bisa menunggu jawaban browser", e);
            showStatus("Aplikasi tidak bisa menerima jawaban dari browser. Tutup aplikasi ini, buka lagi, lalu coba lagi.", false);
            return;
        }
        signIn = attempt;
        Task<GmailAccount> task = new Task<>() {
            @Override
            protected GmailAccount call() throws Exception {
                GmailAccount account = attempt.await();
                if (signIn == attempt) account.save(userId); // dibatalkan saat Google menjawab: jangan disimpan
                return account;
            }
        };
        task.setOnSucceeded(e -> {
            if (signIn != attempt) return;
            connected = true;
            close(); // pesan berhasil ditampilkan pemanggil: dialog baru di sini menahan pembaruan layar
        });
        task.setOnFailed(e -> {
            attempt.close();
            if (signIn != attempt) return;
            signIn = null;
            setBusy(false);
            AppLog.error("Gmail belum terhubung", task.getException());
            showStatus(task.getException() instanceof IllegalStateException ? AgentUi.problemText(task.getException())
                    : "Gmail belum terhubung karena izinnya tidak bisa disimpan. Coba lagi.", false);
        });
        setBusy(true);
        showStatus("Selesaikan di browser. Halaman ini lanjut sendiri setelah kamu memberi izin.", true);
        Browser.open(attempt.url());
        Thread worker = new Thread(task, "pinnacle-gmail");
        worker.setDaemon(true);
        worker.start();
    }

    private void setBusy(boolean busy) {
        btnConnect.setDisable(busy);
        btnConnect.setText(busy ? "Menunggu browser…" : "Masuk dengan Google");
        btnFile.setDisable(busy);
        txtClientId.setDisable(busy);
        txtClientSecret.setDisable(busy);
    }

    private void stopWaiting() {
        GoogleSignIn waiting = signIn;
        signIn = null;
        if (waiting != null) waiting.close();
    }

    @FXML private void handleCancel() { close(); }

    private void close() {
        stopWaiting();
        btnConnect.getScene().getWindow().hide();
    }

    private void fail(String message, TextField field) {
        showStatus(message, false);
        field.requestFocus();
    }

    private void showStatus(String text, boolean success) {
        lblStatus.getStyleClass().removeAll("field-hint", "auth-error", "auth-success");
        lblStatus.getStyleClass().add(success ? "auth-success" : "auth-error");
        lblStatus.setText(text);
    }
}
