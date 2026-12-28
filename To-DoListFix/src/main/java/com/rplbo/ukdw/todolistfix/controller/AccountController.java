package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AccountData;
import com.rplbo.ukdw.todolistfix.util.Accounts;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.PinService;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.input.MouseEvent;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;

/** Halaman Akun & privasi, dibuka dari kartu nama pengguna di sidebar. */
public class AccountController {

    @FXML private Label lblname;
    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblPin;
    @FXML private Button btnPin;
    @FXML private Label lblQuotation;
    @FXML private Button btnQuotation;
    @FXML private Label lblFolder;
    @FXML private Button btnExport;
    @FXML private Button btnDelete;

    public static void open() { ShellSupport.account(); }

    @FXML
    public void initialize() {
        ShellSupport.init(lblname, lblJmMntDtk, lblTglBlnThn);
        showPin();
        showQuotation();
        lblFolder.setText("Lokasinya di " + DatabaseUtil.logDir().getParent() + ". Dokumen untuk klien ada di "
                + AgentSession.executor().outputDir() + ".");
    }

    private void showPin() {
        boolean exists = true;
        try {
            exists = PinService.hasPin(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca PIN", e);
        }
        lblPin.setText(exists
                ? "PIN 6 digit diminta setiap kali agen akan membuat dokumen untuk klien. Untuk menggantinya, atau bila kamu lupa, siapkan password akunmu."
                : "Kamu belum punya PIN. PIN 6 digit diminta setiap kali agen akan membuat dokumen untuk klien.");
        btnPin.setText(exists ? "Ganti PIN" : "Buat PIN");
    }

    @FXML
    private void handlePin() {
        if (!PinDialog.change(btnPin.getScene().getWindow(), SessionHelper.getUserId(), btnPin.getText())) return;
        showPin();
        DialogUtil.showSuccess("PIN tersimpan", "Pakai PIN baru ini saat menyetujui dokumen untuk klien.");
    }

    private void showQuotation() {
        QuotationProfile profile = null;
        try {
            profile = QuotationProfile.find(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca profil penawaran", e);
        }
        lblQuotation.setText(profile == null
                ? "Belum diisi. Penawaran untuk klien butuh nama, kontak, dan termin pembayaranmu."
                : "Penawaran dikirim atas nama " + profile.name() + " (" + profile.contact() + "), berlaku " + profile.validDays() + " hari, "
                        + (profile.taxLabel() == null ? "tanpa pajak" : "dengan " + profile.taxLabel()) + ".");
        btnQuotation.setText(profile == null ? "Isi profil" : "Ubah profil");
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
        if (!confirmPassword("Ekspor data", "File JSON-nya berisi proyek, klien, tugas, profil penawaran, dan log aktivitasmu, tanpa password dan PIN. "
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
        PasswordField password = passwordField();
        boolean deleted = new FormDialog(btnDelete.getScene().getWindow(), "Hapus akun " + lblname.getText() + "?",
                "Semua proyek, tugas, profil penawaran, log aktivitas, dan PIN akun ini dihapus permanen dan tidak bisa dikembalikan. Ekspor datamu dulu bila masih perlu.\n\n"
                        + "Dokumen untuk klien di " + AgentSession.executor().outputDir() + " tidak ikut dihapus.",
                FormDialog.body(FormDialog.field("Password akun", password))).askDanger("Hapus permanen", () -> {
                    if (AgentSession.isExecuting()) return "Rencana agen sedang dijalankan. Tunggu sampai selesai, lalu coba lagi.";
                    String problem = passwordProblem(password);
                    if (problem == null) AccountData.delete(userId);
                    return problem;
                });
        if (!deleted) return;
        ShellSupport.logout();
        DialogUtil.showSuccess("Akun dihapus", "Semua datanya sudah dihapus dari aplikasi ini.");
    }

    private static String passwordProblem(PasswordField password) throws SQLException {
        if (password.getText().isEmpty()) return "Isi password akunmu.";
        Accounts.Check owned = Accounts.confirm(SessionHelper.getUserId(), password.getText());
        return owned.user() != null ? null : owned.problem("Password akun salah.");
    }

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
