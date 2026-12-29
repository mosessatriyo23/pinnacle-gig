package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.util.AiService;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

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

    private Runnable onSaved;
    private KategoriDao kategoriDao;
    private Kategori kategoriEdit;
    private boolean isEditMode = false;
    private int currentUserId;

    /** Menampilkan form proyek dan menunggu sampai ditutup. {@code project} null berarti proyek baru. */
    static void open(Window owner, Kategori project, Runnable onSaved) {
        try {
            FXMLLoader loader = new FXMLLoader(ToDoListApplication.class.getResource("formkategori.fxml"));
            Parent root = loader.load();
            loader.<FormKategoriController>getController().initData(new KategoriDAOManager(), onSaved, project);
            Stage stage = new Stage(StageStyle.UNDECORATED);
            stage.setTitle(project == null ? "Tambah Proyek Baru" : "Edit Proyek");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.initOwner(owner);
            stage.setScene(new Scene(root));
            stage.showAndWait();
        } catch (Exception e) {
            AppLog.error("Gagal membuka form proyek", e);
            DialogUtil.showFailure("Form proyek tidak bisa dibuka");
        }
    }

    public void initData(KategoriDao dao, Runnable onSaved, Kategori kategoriToEdit) {
        this.kategoriDao = dao;
        this.onSaved = onSaved;
        this.kategoriEdit = kategoriToEdit;
        this.currentUserId = SessionHelper.getUserId();

        if (this.currentUserId == -1) {
            DialogUtil.showWarning("Masuk dulu", "Kamu harus masuk untuk mengelola proyek.");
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
            if (btnSimpan != null) btnSimpan.setText("Simpan perubahan");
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
            DialogUtil.showWarning("Isian belum lengkap", "Nama proyek harus diisi.");
            txtNamaKategori.requestFocus();
            return;
        }
        String klien = txtKlien != null ? txtKlien.getText().trim() : "";
        Long fee;
        Integer revisi;
        try {
            fee = parseRupiah(txtFee != null ? txtFee.getText() : "");
        } catch (NumberFormatException e) {
            DialogUtil.showWarning("Periksa isian", "Fee harus berupa angka, mis. 2.500.000.");
            txtFee.requestFocus();
            return;
        }
        try {
            String r = txtRevisi != null ? txtRevisi.getText().trim() : "";
            revisi = r.isEmpty() ? null : Integer.valueOf(r);
            if (revisi != null && revisi < 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            DialogUtil.showWarning("Periksa isian", "Kuota revisi harus angka bulat, mis. 2.");
            txtRevisi.requestFocus();
            return;
        }
        if (this.currentUserId == -1) {
            DialogUtil.showWarning("Masuk dulu", "Kamu harus masuk untuk menyimpan proyek.");
            return;
        }

        try {
            boolean sukses;
            String pesanAksi;
            Kategori kategoriProses;

            if (isEditMode) {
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
                DialogUtil.showSuccess("Proyek " + pesanAksi, "\"" + namaKategori + "\" sudah tersimpan.");
                if (onSaved != null) onSaved.run();
                closeForm();
            } else {
                DialogUtil.showError("Proyek tidak tersimpan", "Proyek ini mungkin sudah dihapus.");
            }
        } catch (SQLException e) {
            AppLog.error("Gagal menyimpan proyek", e);
            DialogUtil.showFailure("Proyek tidak tersimpan");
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

}
