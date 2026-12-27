package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import com.rplbo.ukdw.todolistfix.util.AiService;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/**
 * Dialog "Pengaturan AI": alamat proxy, kode akses, dan tes koneksi. Kode akses hanya ditulis ke file
 * pengaturan; jangan pernah memasukkannya ke pesan atau log.
 */
public class AiSettingsController {

    @FXML private Label lblSource;
    @FXML private TextField txtBaseUrl;
    @FXML private PasswordField txtAccessCode;
    @FXML private Button btnTest;
    @FXML private Button btnSave;
    @FXML private Label lblStatus;

    /** Menampilkan dialog dan menunggu sampai ditutup. */
    static void open(Window owner) {
        try {
            Stage stage = new Stage(StageStyle.UNDECORATED);
            stage.setTitle("Pengaturan AI");
            stage.initOwner(owner);
            stage.initModality(Modality.WINDOW_MODAL);
            stage.setScene(new Scene(FXMLLoader.load(ToDoListApplication.class.getResource("pengaturanai.fxml"))));
            stage.showAndWait();
        } catch (Exception e) {
            AppLog.error("Gagal membuka pengaturan AI", e);
            DialogUtil.showFailure("Pengaturan AI tidak bisa dibuka");
        }
    }

    @FXML
    public void initialize() {
        txtBaseUrl.setText(nullToEmpty(ClaudeClientFactory.baseUrl()));
        txtAccessCode.setText(nullToEmpty(ClaudeClientFactory.accessCode()));
        if (ClaudeClientFactory.proxySetByEnvironment()) {
            // Environment variable selalu menang, jadi menyimpan di sini tidak akan berpengaruh.
            showSource("Pengaturan ini berasal dari environment variable PINNACLE_…, jadi tidak bisa diubah di sini.");
            txtBaseUrl.setDisable(true);
            txtAccessCode.setDisable(true);
            btnSave.setDisable(true);
        } else if (txtBaseUrl.getText().isEmpty() && ClaudeClientFactory.isActive()) {
            showSource("AI sudah aktif memakai API key dari environment variable. Isi kolom di bawah hanya bila ingin memakai proxy.");
        }
        if (!txtBaseUrl.getText().isEmpty() && !ClaudeClientFactory.isActive()) showStatus(ClaudeClientFactory.problem(), false);
    }

    private void showSource(String text) {
        lblSource.setText(text);
        lblSource.setVisible(true);
        lblSource.setManaged(true);
    }

    @FXML
    private void handleTest() {
        Proxy proxy = read();
        if (proxy == null) return;
        if (proxy.baseUrl == null) {
            fail("Isi alamat proxy dan kode akses dulu.", txtBaseUrl);
            return;
        }
        Task<Void> test = new Task<>() {
            @Override
            protected Void call() {
                AiService.testConnection(proxy.baseUrl, proxy.accessCode);
                return null;
            }
        };
        test.setOnSucceeded(e -> {
            setBusy(false);
            showStatus("Terhubung. AI siap dipakai" + (btnSave.isDisabled() ? "." : " setelah kamu simpan."), true);
        });
        test.setOnFailed(e -> {
            setBusy(false);
            showStatus(AiService.errorMessage(test.getException()), false);
        });
        setBusy(true);
        Thread worker = new Thread(test, "pinnacle-ai-test");
        worker.setDaemon(true);
        worker.start();
    }

    private void setBusy(boolean busy) {
        btnTest.setDisable(busy);
        btnTest.setText(busy ? "Menghubungi…" : "Tes koneksi");
        if (busy) lblStatus.setText("");
    }

    @FXML
    private void handleSave() {
        Proxy proxy = read();
        if (proxy == null) return;
        try {
            ClaudeClientFactory.saveProxy(proxy.baseUrl, proxy.accessCode);
        } catch (Exception e) {
            AppLog.error("Gagal menyimpan pengaturan AI", e);
            showStatus("Pengaturan belum tersimpan. Pastikan file ini bisa ditulis: " + ClaudeClientFactory.configFile(), false);
            return;
        }
        AiService.reconnect();
        AgentSession.reconnect();
        close();
    }

    @FXML
    private void handleCancel() {
        close();
    }

    private void close() {
        btnSave.getScene().getWindow().hide();
    }

    private record Proxy(String baseUrl, String accessCode) {}

    /** Isian yang sudah diperiksa, dengan nilai null bila keduanya dikosongkan; null bila ada yang salah. */
    private Proxy read() {
        String code = txtAccessCode.getText().trim();
        if (txtBaseUrl.getText().isBlank() && code.isEmpty()) return new Proxy(null, null);
        if (txtBaseUrl.getText().isBlank()) return fail("Isi juga alamat proxy.", txtBaseUrl);
        String baseUrl;
        try {
            baseUrl = ClaudeClientFactory.normalizeBaseUrl(txtBaseUrl.getText());
        } catch (IllegalArgumentException e) {
            return fail(e.getMessage(), txtBaseUrl);
        }
        if (code.isEmpty()) return fail("Isi juga kode aksesnya.", txtAccessCode);
        if (!code.matches("[!-~]+")) return fail("Kode akses hanya boleh berisi huruf, angka, dan tanda baca, tanpa spasi.", txtAccessCode);
        return new Proxy(baseUrl, code);
    }

    private Proxy fail(String message, TextField field) {
        showStatus(message, false);
        field.requestFocus();
        return null;
    }

    private void showStatus(String text, boolean success) {
        lblStatus.getStyleClass().removeAll("auth-error", "auth-success");
        lblStatus.getStyleClass().add(success ? "auth-success" : "auth-error");
        lblStatus.setText(text);
    }

    private static String nullToEmpty(String s) { return s == null ? "" : s; }
}
