package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import com.rplbo.ukdw.todolistfix.util.AccountData;
import com.rplbo.ukdw.todolistfix.util.Accounts;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.Gmail;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.PinService;
import com.rplbo.ukdw.todolistfix.util.ProfilePhoto;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.UserProfile;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;

/** Halaman Pengaturan, dibuka dari menu "Pengaturan" dan dari kartu pengguna di sidebar. Setiap tab adalah satu kelompok kartu. */
public class SettingsController {

    private static final double PHOTO_SIZE = 84;
    /** Cukup untuk nama lengkap, dan tetap terbaca di sidebar. */
    private static final int MAX_TEXT = 40;


    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private ToggleButton tabProfile;
    @FXML private ToggleButton tabAi;
    @FXML private ToggleButton tabMail;
    @FXML private ToggleButton tabData;
    @FXML private ScrollPane pageScroll;
    @FXML private VBox paneProfile;
    @FXML private VBox paneAi;
    @FXML private VBox paneMail;
    @FXML private VBox paneData;
    @FXML private StackPane photoBox;
    @FXML private Label lblDisplayName;
    @FXML private Label lblJob;
    @FXML private Label lblUsername;
    @FXML private Button btnPhoto;
    @FXML private Button btnRemovePhoto;
    @FXML private Label lblAi;
    @FXML private Button btnAi;
    @FXML private Label lblGmail;
    @FXML private Button btnGmail;
    @FXML private Button btnGmailOff;
    @FXML private Label lblPin;
    @FXML private Button btnPin;
    @FXML private Label lblQuotation;
    @FXML private Button btnQuotation;
    @FXML private Label lblFolder;
    @FXML private Button btnExport;
    @FXML private Button btnDelete;

    /** Null hanya bila profilnya gagal dibaca. */
    private UserProfile profile;

    public static void open() { ShellSupport.settings(); }

    @FXML
    public void initialize() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);
        ToggleGroup tabs = new ToggleGroup();
        tabs.getToggles().addAll(tabProfile, tabAi, tabMail, tabData);
        tabs.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) tabs.selectToggle(was); // selalu ada satu tab yang terpilih
            else showTab();
        });
        tabs.selectToggle(tabProfile);
        showProfile();
        showQuotation();
        showAi();
        showGmail();
        showPin();
        lblFolder.setText("Lokasinya di " + DatabaseUtil.logDir().getParent() + ". Dokumen untuk klien ada di "
                + AgentSession.executor().outputDir() + ".");
    }

    private void showTab() {
        for (var tab : Map.of(tabProfile, paneProfile, tabAi, paneAi, tabMail, paneMail, tabData, paneData).entrySet()) {
            tab.getValue().setVisible(tab.getKey().isSelected());
            tab.getValue().setManaged(tab.getKey().isSelected());
        }
        pageScroll.setVvalue(0);
    }

    // ------------------------------------------------------------------ profil

    private void showProfile() {
        try {
            profile = UserProfile.find(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca profil", e);
        }
        boolean known = profile != null;
        boolean photo = known && profile.photo() != null;
        lblDisplayName.setText(known ? profile.name() : "Pengguna");
        lblJob.setText(known && profile.job() != null ? profile.job() : "Pekerjaan belum diisi");
        lblUsername.setText(known ? "Username untuk masuk: " + profile.username() : "");
        UserCard.showPhoto(photoBox, photo ? profile.photo() : null, PHOTO_SIZE);
        btnPhoto.setText(photo ? "Ganti foto" : "Pilih foto");
        btnRemovePhoto.setVisible(photo);
        btnRemovePhoto.setManaged(photo);
        if (btnPhoto.getScene() != null) UserCard.show(btnPhoto.getScene().getRoot());
    }

    @FXML
    private void handleProfile() {
        TextField name = textField("displayNameField", "Kosong = pakai username", profile == null ? null : profile.displayName());
        TextField job = textField("jobField", "Misalnya Desainer grafis", profile == null ? null : profile.job());
        boolean saved = new FormDialog(btnPhoto.getScene().getWindow(), "Ubah profil",
                "Tampil di aplikasi ini saja. Nama di dokumen klien diatur di profil penawaran.",
                FormDialog.body(FormDialog.field("Nama tampilan", name), FormDialog.field("Pekerjaan", job))).ask("Simpan", () -> {
                    if (name.getText().strip().length() > MAX_TEXT) return "Nama tampilan paling panjang " + MAX_TEXT + " karakter.";
                    if (job.getText().strip().length() > MAX_TEXT) return "Pekerjaan paling panjang " + MAX_TEXT + " karakter.";
                    UserProfile.saveText(SessionHelper.getUserId(), blankToNull(name.getText()), blankToNull(job.getText()));
                    return null;
                });
        if (saved) showProfile();
    }

    @FXML
    private void handlePhoto() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Pilih foto profil");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Foto", "*.jpg", "*.jpeg", "*.png", "*.gif", "*.bmp"));
        File file = chooser.showOpenDialog(btnPhoto.getScene().getWindow());
        if (file != null) usePhoto(file.toPath());
    }

    void usePhoto(Path file) {
        try {
            UserProfile.savePhoto(SessionHelper.getUserId(), ProfilePhoto.read(file));
            showProfile();
        } catch (ProfilePhoto.Unusable e) {
            AppLog.error("Foto profil tidak bisa dibaca", e);
            DialogUtil.showError("Foto tidak bisa dipakai", e.getMessage());
        } catch (Exception e) {
            AppLog.error("Gagal menyimpan foto profil", e);
            DialogUtil.showFailure("Foto belum tersimpan");
        }
    }

    @FXML
    private void handleRemovePhoto() {
        try {
            UserProfile.savePhoto(SessionHelper.getUserId(), null);
            btnPhoto.requestFocus(); // tombol ini sendiri akan hilang
            showProfile();
        } catch (SQLException e) {
            AppLog.error("Gagal menghapus foto profil", e);
            DialogUtil.showFailure("Foto belum terhapus");
        }
    }

    // ------------------------------------------------------------------ AI

    private void showAi() {
        String problem = AgentSession.aiProblem();
        boolean unset = ClaudeClientFactory.NOT_SET.equals(problem);
        lblAi.setText(unset ? "AI belum aktif. Hubungkan dengan kode akses proxy atau API key Anthropic supaya agen dan tombol AI bisa dipakai."
                : problem != null ? problem
                : "AI aktif " + (ClaudeClientFactory.usesBuiltIn() ? "lewat koneksi bawaan aplikasi, dengan jatah harian bersama."
                        : ClaudeClientFactory.usesProxy() ? "lewat proxy." : ClaudeClientFactory.keySetByEnvironment()
                        ? "dengan API key dari environment variable." : "dengan API key yang tersimpan di komputer ini.")
                        + " Model yang dipakai: " + ClaudeClientFactory.model() + ".");
        btnAi.setText(unset ? "Hubungkan AI" : "Ubah koneksi AI");
    }

    @FXML
    private void handleAi() {
        AiSettingsController.open(btnAi.getScene().getWindow());
        showAi();
    }

    // ------------------------------------------------------------------ email

    private GmailAccount gmail() {
        try {
            return GmailAccount.find(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca akun Gmail", e);
            return null;
        }
    }

    private void showGmail() {
        GmailAccount account = gmail();
        lblGmail.setText(account == null
                ? "Belum terhubung. Tanpa Gmail, email dari agen disimpan sebagai draf dan kamu mengirimnya sendiri."
                : "Terhubung. Email yang kamu setujui dikirim dari " + account.email() + ".");
        btnGmail.setText(account == null ? "Hubungkan Gmail" : "Ubah koneksi");
        btnGmailOff.setVisible(account != null);
        btnGmailOff.setManaged(account != null);
    }

    @FXML
    private void handleGmail() {
        boolean connected = GmailSettingsController.open(btnGmail.getScene().getWindow());
        showGmail();
        if (connected) DialogUtil.showSuccess("Gmail terhubung", "Buat pesan lewat agen, isi email penerimanya di Tinjau Rencana, lalu setujui dengan PIN.");
    }

    @FXML
    private void handleGmailOff() {
        GmailAccount account = gmail();
        if (account == null || !DialogUtil.showConfirm("Putuskan Gmail?", "Email dari agen kembali disimpan sebagai draf sampai kamu "
                + "menghubungkan Gmail lagi. Email yang sudah terkirim tidak berubah.", "Putuskan")) return;
        try {
            GmailAccount.delete(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal memutuskan Gmail", e);
            DialogUtil.showFailure("Gmail belum terputus");
            return;
        }
        btnGmail.requestFocus(); // tombol ini sendiri akan hilang
        showGmail();
        revokeAtGoogle(account);
    }

    /** Izinnya sudah dihapus dari komputer ini; cabut juga di akun Google-nya. */
    private static void revokeAtGoogle(GmailAccount account) {
        Thread t = new Thread(() -> {
            if (Gmail.revoke(account)) return;
            Platform.runLater(() -> DialogUtil.showWarning("Izin di Google belum dicabut", "Gmail sudah terputus dari aplikasi ini, tetapi "
                    + "Google belum bisa diberi tahu. Cabut izinnya di myaccount.google.com/connections."));
        }, "pinnacle-gmail-revoke");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ keamanan dan data

    private void showPin() {
        boolean exists = true;
        try {
            exists = PinService.hasPin(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca PIN", e);
        }
        lblPin.setText(exists
                ? "PIN 6 digit diminta setiap kali dokumen dibuat atau email dikirim untuk klien. Untuk menggantinya, atau bila kamu lupa, siapkan password akunmu."
                : "Kamu belum punya PIN. PIN 6 digit diminta setiap kali dokumen dibuat atau email dikirim untuk klien.");
        btnPin.setText(exists ? "Ganti PIN" : "Buat PIN");
    }

    @FXML
    private void handlePin() {
        if (!PinDialog.change(btnPin.getScene().getWindow(), SessionHelper.getUserId(), btnPin.getText())) return;
        showPin();
        DialogUtil.showSuccess("PIN tersimpan", "Pakai PIN baru ini saat menyetujui dokumen atau email untuk klien.");
    }

    private void showQuotation() {
        QuotationProfile quotation = null;
        try {
            quotation = QuotationProfile.find(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca profil penawaran", e);
        }
        lblQuotation.setText(quotation == null
                ? "Belum diisi. Penawaran untuk klien butuh nama, kontak, dan termin pembayaranmu."
                : "Penawaran dikirim atas nama " + quotation.name() + " (" + quotation.contact() + "), berlaku " + quotation.validDays() + " hari, "
                        + (quotation.taxLabel() == null ? "tanpa pajak" : "dengan " + quotation.taxLabel()) + ".");
        btnQuotation.setText(quotation == null ? "Isi profil penawaran" : "Ubah profil penawaran");
    }

    @FXML
    private void handleQuotation() {
        try {
            if (!QuotationProfileDialog.edit(btnQuotation.getScene().getWindow(), SessionHelper.getUserId())) return;
        } catch (SQLException e) {
            AppLog.error("Gagal membaca profil penawaran", e);
            DialogUtil.showFailure("Profil penawaran tidak bisa dibuka");
            return;
        }
        showQuotation();
        DialogUtil.showSuccess("Profil tersimpan", "Penawaran berikutnya memakai profil ini.");
    }

    @FXML
    private void handleExport() {
        if (!confirmPassword("Ekspor data", "File JSON-nya berisi profil dan foto, proyek, klien, tugas, profil penawaran, dan log aktivitasmu, tanpa password, PIN, dan izin Gmail. "
                + "Simpan di tempat yang aman.", "Pilih lokasi file")) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Simpan data akun");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("File JSON", "*.json"));
        chooser.setInitialFileName("pinnacle-gig-data-" + LocalDate.now() + ".json");
        File file = chooser.showSaveDialog(btnExport.getScene().getWindow());
        if (file != null) export(file.toPath());
    }

    static void export(Path file) {
        try {
            AccountData.export(SessionHelper.getUserId(), file);
            DialogUtil.showSuccess("Data diekspor", "Tersimpan di " + file);
        } catch (Exception e) {
            AppLog.error("Ekspor data gagal", e);
            DialogUtil.showError("Data tidak bisa diekspor", "Pilih folder lain, atau tutup file itu bila sedang terbuka, lalu coba lagi."
                    + AppLog.locationHint());
        }
    }

    private boolean confirmPassword(String title, String subtitle, String action) {
        PasswordField password = passwordField();
        return new FormDialog(btnExport.getScene().getWindow(), title, subtitle, FormDialog.body(FormDialog.field("Password akun", password)))
                .ask(action, () -> passwordProblem(password));
    }

    @FXML
    private void handleDelete() {
        int userId = SessionHelper.getUserId();
        GmailAccount gmail = gmail();
        PasswordField password = passwordField();
        boolean deleted = new FormDialog(btnDelete.getScene().getWindow(), "Hapus akun " + (profile == null ? "ini" : profile.username()) + "?",
                "Semua proyek, tugas, profil, foto, profil penawaran, log aktivitas, izin Gmail, dan PIN akun ini dihapus permanen dan tidak bisa dikembalikan. Ekspor datamu dulu bila masih perlu.\n\n"
                        + "Dokumen untuk klien di " + AgentSession.executor().outputDir() + " tidak ikut dihapus.",
                FormDialog.body(FormDialog.field("Password akun", password))).askDanger("Hapus permanen", () -> {
                    if (AgentSession.isExecuting()) return "Rencana agen sedang dijalankan. Tunggu sampai selesai, lalu coba lagi.";
                    String problem = passwordProblem(password);
                    if (problem == null) AccountData.delete(userId);
                    return problem;
                });
        if (!deleted) return;
        ShellSupport.logout();
        if (gmail != null) revokeAtGoogle(gmail);
        DialogUtil.showSuccess("Akun dihapus", "Semua datanya sudah dihapus dari aplikasi ini.");
    }

    private static String passwordProblem(PasswordField password) throws SQLException {
        if (password.getText().isEmpty()) return "Isi password akunmu.";
        Accounts.Check owned = Accounts.confirm(SessionHelper.getUserId(), password.getText());
        return owned.user() != null ? null : owned.problem("Password akun salah.");
    }

    private static TextField textField(String id, String prompt, String value) {
        TextField field = new TextField(value == null ? "" : value);
        field.setId(id);
        field.setPromptText(prompt);
        return field;
    }

    private static String blankToNull(String text) { return text.isBlank() ? null : text.strip(); }

    private static PasswordField passwordField() {
        PasswordField field = new PasswordField();
        field.setId("passwordField");
        field.setPromptText("Password akun");
        return field;
    }

    @FXML private void handleHomeClick(MouseEvent e) { ShellSupport.home(); }
    @FXML private void handleAgentClick(MouseEvent e) { ShellSupport.agent(); }
    @FXML private void handleLogClick(MouseEvent e) { ShellSupport.activity(); }
    @FXML private void handleSemuaTugasClick(MouseEvent e) { ShellSupport.tasks(); }
    @FXML private void handleKategoriClick(MouseEvent e) { ShellSupport.categories(); }
    @FXML private void handlePrioritasClick(MouseEvent e) { ShellSupport.priorities(); }
    @FXML private void handleLogoutClick(MouseEvent e) { ShellSupport.logout(); }
    @FXML private void handleExitClick(MouseEvent e) { ShellSupport.exit(); }
}
