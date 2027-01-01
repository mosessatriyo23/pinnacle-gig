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
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/**
 * Dialog "Pengaturan AI": terhubung lewat proxy atau dengan API key sendiri, dan tes koneksi. Kode akses dan
 * API key hanya ditulis ke file pengaturan; jangan pernah memasukkannya ke pesan atau log.
 */
public class AiSettingsController {

    /** Yang boleh ada di header HTTP, tanpa spasi. */
    private static final String PRINTABLE = "[!-~]*";

    @FXML private Label lblSource;
    @FXML private ToggleButton btnProxy;
    @FXML private ToggleButton btnApiKey;
    @FXML private VBox proxyFields;
    @FXML private VBox apiKeyFields;
    @FXML private TextField txtBaseUrl;
    @FXML private PasswordField txtAccessCode;
    @FXML private PasswordField txtApiKey;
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
        boolean builtIn = ClaudeClientFactory.usesBuiltIn();
        // Kode bawaan tidak diisikan, supaya tidak ikut tersimpan sebagai pengaturan pengguna dan basi di sana.
        txtBaseUrl.setText(builtIn ? "" : nullToEmpty(ClaudeClientFactory.baseUrl()));
        txtAccessCode.setText(builtIn ? "" : nullToEmpty(ClaudeClientFactory.accessCode()));
        txtApiKey.setText(nullToEmpty(ClaudeClientFactory.apiKey()));
        boolean keyInUse = !ClaudeClientFactory.usesProxy()
                && (ClaudeClientFactory.keySetByEnvironment() || ClaudeClientFactory.apiKey() != null);
        ToggleGroup mode = new ToggleGroup();
        mode.getToggles().addAll(btnProxy, btnApiKey);
        mode.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) mode.selectToggle(was); // selalu ada satu cara yang terpilih
            else showMode();
        });
        mode.selectToggle(keyInUse ? btnApiKey : btnProxy);
        if (ClaudeClientFactory.proxySetByEnvironment()) {
            // Environment variable selalu menang, jadi menyimpan di sini tidak akan berpengaruh.
            showSource("Pengaturan ini berasal dari environment variable PINNACLE_…, jadi tidak bisa diubah di sini.");
            txtBaseUrl.setDisable(true);
            txtAccessCode.setDisable(true);
            btnApiKey.setDisable(true);
            btnSave.setDisable(true);
        } else if (builtIn) {
            showSource("AI sudah aktif lewat koneksi bawaan aplikasi. Isi di bawah hanya bila ingin memakai koneksi sendiri.");
        } else if (keyInUse && ClaudeClientFactory.keySetByEnvironment()) {
            showSource("AI sudah aktif memakai API key dari environment variable. Pilih \"Kode akses proxy\" hanya bila ingin memakai proxy.");
        }
        if (!txtBaseUrl.getText().isEmpty() && !ClaudeClientFactory.isActive()) showStatus(ClaudeClientFactory.problem(), false);
    }

    private void showMode() {
        boolean key = btnApiKey.isSelected();
        proxyFields.setVisible(!key);
        apiKeyFields.setVisible(key);
        lblStatus.setText("");
        // API key dari environment variable selalu menang, jadi menyimpan yang lain tidak akan berpengaruh.
        txtApiKey.setDisable(ClaudeClientFactory.keySetByEnvironment());
        btnSave.setDisable(key && ClaudeClientFactory.keySetByEnvironment());
    }

    private void showSource(String text) {
        lblSource.setText(text);
        lblSource.setVisible(true);
        lblSource.setManaged(true);
    }

    @FXML
    private void handleTest() {
        boolean environmentKey = btnApiKey.isSelected() && ClaudeClientFactory.keySetByEnvironment();
        Connection typed = environmentKey ? new Connection(null, null) : read();
        if (typed == null) return;
        boolean builtIn = typed.secret == null && btnProxy.isSelected() && ClaudeClientFactory.usesBuiltIn();
        if (typed.secret == null && !environmentKey && !builtIn) {
            askToFillIn();
            return;
        }
        Connection tested = builtIn ? new Connection(ClaudeClientFactory.baseUrl(), ClaudeClientFactory.accessCode()) : typed;
        Task<Void> test = new Task<>() {
            @Override
            protected Void call() {
                AiService.testConnection(tested.baseUrl, tested.secret);
                return null;
            }
        };
        test.setOnSucceeded(e -> {
            setBusy(false);
            showStatus("Terhubung. AI siap dipakai" + (builtIn || btnSave.isDisabled() ? "." : " setelah kamu simpan."), true);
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
        Connection typed = read();
        if (typed == null) return;
        boolean key = btnApiKey.isSelected();
        if (typed.secret == null && (key ? ClaudeClientFactory.usesProxy() : ClaudeClientFactory.apiKey() != null)) {
            askToFillIn(); // kolom kosong hanya menghapus cara yang sedang dipakai, bukan yang di pilihan lain
            return;
        }
        try {
            if (key) ClaudeClientFactory.saveApiKey(typed.secret);
            else ClaudeClientFactory.saveProxy(typed.baseUrl, typed.secret);
        } catch (Exception e) {
            AppLog.error("Gagal menyimpan pengaturan AI", e);
            showStatus("Pengaturan belum tersimpan. Pastikan file ini bisa ditulis: " + ClaudeClientFactory.configFile(), false);
            return;
        }
        AiService.reconnect();
        close();
    }

    @FXML
    private void handleCancel() {
        close();
    }

    private void close() {
        btnSave.getScene().getWindow().hide();
    }

    /**
     * @param baseUrl alamat proxy, atau null untuk API key
     * @param secret  kode akses proxy atau API key
     */
    private record Connection(String baseUrl, String secret) {}

    private void askToFillIn() {
        if (btnApiKey.isSelected()) fail("Isi API key dulu.", txtApiKey);
        else fail("Isi alamat proxy dan kode akses dulu.", txtBaseUrl);
    }

    /** Isian yang sudah diperiksa, dengan nilai null bila semua kolomnya dikosongkan; null bila ada yang salah. */
    private Connection read() {
        if (btnApiKey.isSelected()) {
            String key = txtApiKey.getText().trim();
            if (!key.matches(PRINTABLE)) return fail("API key hanya boleh berisi huruf, angka, dan tanda baca, tanpa spasi.", txtApiKey);
            return new Connection(null, key.isEmpty() ? null : key);
        }
        String code = txtAccessCode.getText().trim();
        if (txtBaseUrl.getText().isBlank() && code.isEmpty()) return new Connection(null, null);
        if (txtBaseUrl.getText().isBlank()) return fail("Isi juga alamat proxy.", txtBaseUrl);
        String baseUrl;
        try {
            baseUrl = ClaudeClientFactory.normalizeBaseUrl(txtBaseUrl.getText());
        } catch (IllegalArgumentException e) {
            return fail(e.getMessage(), txtBaseUrl);
        }
        if (code.isEmpty()) return fail("Isi juga kode aksesnya.", txtAccessCode);
        if (!code.matches(PRINTABLE)) return fail("Kode akses hanya boleh berisi huruf, angka, dan tanda baca, tanpa spasi.", txtAccessCode);
        return new Connection(baseUrl, code);
    }

    private Connection fail(String message, TextField field) {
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
