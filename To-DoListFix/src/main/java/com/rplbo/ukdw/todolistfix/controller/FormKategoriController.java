package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.util.AiService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.sql.SQLException;

public class FormKategoriController {

    @FXML private TextField txtNamaKategori;
    @FXML private TextArea txtDeskripsi;
    @FXML private Button btnSimpan;
    @FXML private TextField txtKlien;
    @FXML private TextField txtFee;
    @FXML private TextField txtRevisi;
    @FXML private Label lblFormTitle;
    @FXML private Label lblFormSubtitle;

    // AI fields
    @FXML private Label lblAiKategori;
    @FXML private Button btnAiKategori;

    private KategoriController kategoriControllerParent;
    private KategoriDao kategoriDao;
    private Kategori kategoriEdit;
    private boolean isEditMode = false;
    private int currentUserId;

    public void initData(KategoriDao dao, KategoriController parent, Kategori kategoriToEdit) {
        this.kategoriDao = dao;
        this.kategoriControllerParent = parent;
        this.kategoriEdit = kategoriToEdit;
        this.currentUserId = SessionHelper.getUserId();

        if (this.currentUserId == -1) {
            showAlert(Alert.AlertType.ERROR, "Error", "Sesi pengguna tidak ditemukan. Silakan login kembali.");
            closeForm();
            return;
        }

        if (kategoriToEdit != null) {
            this.isEditMode = true;
            txtNamaKategori.setText(kategoriToEdit.getNamaKategori());
            if (txtDeskripsi != null && kategoriToEdit.getDeskripsi() != null) {
                txtDeskripsi.setText(kategoriToEdit.getDeskripsi());
            }
            if (txtKlien != null) txtKlien.setText(nullToEmpty(kategoriToEdit.getClientName()));
            if (txtFee != null && kategoriToEdit.getFee() != null) txtFee.setText(String.format(java.util.Locale.forLanguageTag("id-ID"), "%,d", kategoriToEdit.getFee()));
            if (txtRevisi != null && kategoriToEdit.getRevisiKuota() != null) txtRevisi.setText(String.valueOf(kategoriToEdit.getRevisiKuota()));
            if (lblFormTitle != null) lblFormTitle.setText("Edit Proyek");
            if (lblFormSubtitle != null) lblFormSubtitle.setText("Perbarui data klien, fee, dan kuota revisi");
            if (btnSimpan != null) btnSimpan.setText("Update");
        } else {
            this.isEditMode = false;
            txtNamaKategori.clear();
            if (txtDeskripsi != null) txtDeskripsi.clear();
            if (btnSimpan != null) btnSimpan.setText("Simpan");
        }
    }

    // ===== AI FEATURE =====

    @FXML
    private void handleAiKategoriSuggest(ActionEvent event) {
        String nama = txtNamaKategori.getText().trim();
        if (nama.isEmpty()) {
            if (lblAiKategori != null) lblAiKategori.setText("Isi nama proyek terlebih dahulu.");
            return;
        }
        if (lblAiKategori != null) lblAiKategori.setText("⏳ AI sedang membuat saran...");
        if (btnAiKategori != null) btnAiKategori.setDisable(true);

        Task<String> aiTask = new Task<>() {
            @Override
            protected String call() {
                return AiService.suggestKategoriDescription(nama);
            }
        };
        aiTask.setOnSucceeded(e -> {
            String suggestion = aiTask.getValue();
            if (lblAiKategori != null) lblAiKategori.setText(suggestion);
            // Auto-fill description field
            if (txtDeskripsi != null && txtDeskripsi.getText().trim().isEmpty()) {
                txtDeskripsi.setText(suggestion);
            }
            if (btnAiKategori != null) btnAiKategori.setDisable(false);
        });
        aiTask.setOnFailed(e -> {
            if (lblAiKategori != null) lblAiKategori.setText("⚠️ " + AiService.errorMessage(aiTask.getException()));
            if (btnAiKategori != null) btnAiKategori.setDisable(false);
        });
        Thread thread = new Thread(aiTask);
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void handleBatal(ActionEvent event) {
        closeForm();
    }

    // ===== EXISTING METHODS =====

    @FXML
    public void simpanData(ActionEvent event) {
        String namaKategori = txtNamaKategori.getText().trim();
        String deskripsi = (txtDeskripsi != null) ? txtDeskripsi.getText().trim() : "";

        if (namaKategori.isEmpty()) {
            showAlert(Alert.AlertType.ERROR, "Input Tidak Valid", "Nama proyek tidak boleh kosong.");
            txtNamaKategori.requestFocus();
            return;
        }
        String klien = txtKlien != null ? txtKlien.getText().trim() : "";
        Long fee;
        Integer revisi;
        try {
            fee = parseRupiah(txtFee != null ? txtFee.getText() : "");
        } catch (NumberFormatException e) {
            showAlert(Alert.AlertType.ERROR, "Input Tidak Valid", "Fee harus berupa angka, mis. 2.500.000.");
            txtFee.requestFocus();
            return;
        }
        try {
            String r = txtRevisi != null ? txtRevisi.getText().trim() : "";
            revisi = r.isEmpty() ? null : Integer.valueOf(r);
            if (revisi != null && revisi < 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            showAlert(Alert.AlertType.ERROR, "Input Tidak Valid", "Kuota revisi harus angka bulat, mis. 2.");
            txtRevisi.requestFocus();
            return;
        }
        if (this.currentUserId == -1) {
            showAlert(Alert.AlertType.ERROR, "Error Sesi", "Sesi pengguna tidak valid.");
            return;
        }

        try {
            boolean sukses;
            String pesanAksi;
            Kategori kategoriProses;

            if (isEditMode) {
                if (kategoriEdit == null || kategoriEdit.getId() == 0) {
                    showAlert(Alert.AlertType.ERROR, "Error", "Data proyek untuk diedit tidak valid.");
                    return;
                }
                kategoriProses = new Kategori(kategoriEdit.getId(), namaKategori, deskripsi, kategoriEdit.getUserId());
                applyProjectFields(kategoriProses, klien, fee, revisi);
                sukses = kategoriDao.updateKategori(kategoriProses);
                pesanAksi = "diperbarui";
            } else {
                kategoriProses = new Kategori(namaKategori, deskripsi, this.currentUserId);
                applyProjectFields(kategoriProses, klien, fee, revisi);
                sukses = kategoriDao.addKategori(kategoriProses);
                pesanAksi = "ditambahkan";
            }

            if (sukses) {
                showAlert(Alert.AlertType.INFORMATION, "Sukses", "Proyek berhasil " + pesanAksi + ".");
                if (kategoriControllerParent != null) kategoriControllerParent.refreshTampilanKategori();
                closeForm();
            } else {
                showAlert(Alert.AlertType.ERROR, "Gagal", "Gagal menyimpan proyek.");
            }
        } catch (SQLException e) {
            AppLog.error("Gagal menyimpan proyek", e);
            showAlert(Alert.AlertType.ERROR, "Database Error", "Terjadi kesalahan SQL: " + e.getMessage());
        }
    }

    private static void applyProjectFields(Kategori k, String klien, Long fee, Integer revisi) {
        k.setClientName(klien.isEmpty() ? null : klien);
        k.setFee(fee);
        k.setRevisiKuota(revisi);
    }

    /** "2.500.000", "Rp 2,500,000" atau "2500000" -> 2500000; kosong -> null. */
    static Long parseRupiah(String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return null;
        String digits = t.replaceAll("(?i)rp|[\\s.,]", "");
        if (!digits.matches("\\d{1,15}")) throw new NumberFormatException(text);
        return Long.parseLong(digits);
    }

    private static String nullToEmpty(String s) { return s == null ? "" : s; }

    private void closeForm() {
        Node sourceNode = btnSimpan != null ? btnSimpan : txtNamaKategori;
        if (sourceNode != null && sourceNode.getScene() != null) {
            Stage stage = (Stage) sourceNode.getScene().getWindow();
            if (stage != null) stage.close();
        }
    }

    private void showAlert(Alert.AlertType alertType, String title, String message) {
        Alert alert = new Alert(alertType);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
