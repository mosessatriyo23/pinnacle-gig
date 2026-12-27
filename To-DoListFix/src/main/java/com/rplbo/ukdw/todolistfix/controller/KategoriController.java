package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.scene.text.Text;
import javafx.stage.StageStyle;


import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.ResourceBundle;
import java.util.stream.Collectors;

public class KategoriController implements Initializable {

    @FXML private TableView<Kategori> tabell;
    @FXML private TableColumn<Kategori, Void> no;
    @FXML private TableColumn<Kategori, String> namaKategori;
    @FXML private TableColumn<Kategori, String> deskripsi;
    @FXML private TableColumn<Kategori, String> daftarTugasKolom;
    @FXML private TableColumn<Kategori, String> klienKolom;
    @FXML private TableColumn<Kategori, String> feeKolom;

    private ObservableList<Kategori> observableDaftarKategori = FXCollections.observableArrayList();
    private KategoriDao kategoriDao;

    @FXML private HBox btnHome;
    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblname;
    @FXML private Label lblJumlahKategori;

    private int currentUserId;

    private static final String FXML_PATH_PREFIX = "/com/rplbo/ukdw/todolistfix/";

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        this.kategoriDao = new KategoriDAOManager();

        tabell.setItems(observableDaftarKategori);
        if (lblJumlahKategori != null) {
            lblJumlahKategori.textProperty().bind(javafx.beans.binding.Bindings.size(observableDaftarKategori)
                    .asString("Proyek (%d)"));
        }

        this.currentUserId = SessionHelper.getUserId();

        if (lblname != null) {
            if (currentUserId != -1) {
                String name = getUsernameFromDatabase(currentUserId);
                lblname.setText(name != null ? name : "Pengguna");
            } else {
                lblname.setText("Tamu");
            }
        }

        configureTableColumns();
        loadKategoriData();
        startClock();
    }

    private void configureTableColumns() {
        if (no != null) {
            no.setCellFactory(col -> new TableCell<Kategori, Void>() {
                @Override
                protected void updateItem(Void item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                        setText(null);
                    } else {
                        setText(String.valueOf(getIndex() + 1));
                    }
                }
            });
        } else {
            AppLog.warn("Kolom nomor tidak ditemukan di kategori.fxml");
        }

        if (namaKategori != null) {
            namaKategori.setCellValueFactory(new PropertyValueFactory<>("namaKategori"));
        } else {
            AppLog.warn("Kolom nama tidak ditemukan di kategori.fxml");
        }

        if (deskripsi != null) {
            deskripsi.setCellValueFactory(new PropertyValueFactory<>("deskripsi"));
        } else {
            AppLog.warn("Kolom deskripsi tidak ditemukan di kategori.fxml");
        }

        if (klienKolom != null) {
            klienKolom.setCellValueFactory(c -> new SimpleStringProperty(
                    c.getValue().getClientName() == null || c.getValue().getClientName().isBlank() ? "-" : c.getValue().getClientName()));
        }
        if (feeKolom != null) {
            feeKolom.setCellValueFactory(c -> new SimpleStringProperty(
                    c.getValue().getFee() == null ? "-" : String.format(java.util.Locale.forLanguageTag("id-ID"), "Rp %,d", c.getValue().getFee())));
        }

        if (daftarTugasKolom != null) {
            daftarTugasKolom.setCellValueFactory(cellData -> {
                Kategori kategori = cellData.getValue();
                if (kategori == null || kategori.getDaftarTugas() == null || kategori.getDaftarTugas().isEmpty()) {
                    return new SimpleStringProperty("-");
                }
                String daftarJudulTugas = kategori.getDaftarTugas().stream()
                        .map(Task::getJudul)
                        .limit(3)
                        .collect(Collectors.joining(", "));
                if (kategori.getDaftarTugas().size() > 3) {
                    daftarJudulTugas += ", ...";
                }
                return new SimpleStringProperty(daftarJudulTugas);
            });

            daftarTugasKolom.setCellFactory(tc -> {
                TableCell<Kategori, String> cell = new TableCell<>();
                Text text = new Text();
                cell.setGraphic(text);
                cell.setPrefHeight(Control.USE_COMPUTED_SIZE);
                text.wrappingWidthProperty().bind(daftarTugasKolom.widthProperty().subtract(10));
                text.textProperty().bind(cell.itemProperty());
                return cell;
            });
        }
    }

    @FXML private void handleExitClick(MouseEvent event) {
        ToDoListApplication.requestExit();
    }

    @FXML private void handleLogoutClick(MouseEvent event) {
        SessionHelper.clearUserId(); AgentSession.clear();
        try {
            ToDoListApplication.setRoot("login", "Masuk", false);
        } catch (IOException e) {
            AppLog.error("Gagal kembali ke halaman login", e);
            DialogUtil.showFailure("Halaman masuk tidak bisa dibuka");
        }
    }

    private void loadKategoriData() {
        observableDaftarKategori.clear();

        if (this.currentUserId == -1) {
            tabell.setPlaceholder(new Label("Masuk dulu untuk melihat proyek."));
            return;
        }

        try {
            List<Kategori> kategoriPengguna = kategoriDao.getKategoriByUserId(this.currentUserId);

            if (kategoriPengguna == null) {
                kategoriPengguna = Collections.emptyList();
            }

            observableDaftarKategori.setAll(kategoriPengguna);
            if (tabell != null) {
                tabell.refresh();
                if (kategoriPengguna.isEmpty()) {
                    tabell.setPlaceholder(new Label("Belum ada proyek. Klik \"Tambah proyek\" untuk memulai."));
                }
            }
        } catch (SQLException e) {
            AppLog.error("Gagal memuat daftar proyek", e);
            tabell.setPlaceholder(new Label("Proyek gagal dimuat. Buka ulang halaman ini untuk mencoba lagi."));
        }
    }

    private String getUsernameFromDatabase(int userId) {
        String query = "SELECT username FROM users WHERE id = ?";
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("username");
                }
            }
        } catch (SQLException e) {
            AppLog.error("Gagal membaca nama pengguna", e);
        }
        return "Pengguna";
    }

    private void startClock() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);
    }

    private void loadSceneFromEvent(String fxmlFile, MouseEvent event) throws IOException {
        String fxmlPath = FXML_PATH_PREFIX + fxmlFile;
        URL fxmlUrl = getClass().getResource(fxmlPath);
        if (fxmlUrl == null) throw new IOException("Tampilan tidak ditemukan: " + fxmlPath);
        Parent root = FXMLLoader.load(fxmlUrl);
        Stage stage = (Stage) ((javafx.scene.Node) event.getSource()).getScene().getWindow();
        if (stage != null) {
            stage.getScene().setRoot(root);
        } else {
            AppLog.warn("Jendela untuk navigasi tidak ditemukan");
        }
    }

    @FXML private void handleSemuaTugasClick(MouseEvent event) throws IOException { loadSceneFromEvent("semuatugas.fxml", event); }
    @FXML private void handleHomeClick(MouseEvent event) throws IOException { loadSceneFromEvent("todolist.fxml", event); }
    @FXML private void handleKategoriClick(MouseEvent event) throws IOException { loadKategoriData(); }
    @FXML private void handlePrioritasClick(MouseEvent event) throws IOException { loadSceneFromEvent("prioritas.fxml", event); }


    @FXML
    private void handleTambahKategori() {
        if (this.currentUserId == -1) {
            DialogUtil.showWarning("Masuk dulu", "Kamu harus masuk untuk menambah proyek.");
            return;
        }
        bukaFormKategori(null, "Tambah Proyek Baru");
    }

    @FXML
    private void handleEditKategori() {
        if (this.currentUserId == -1) {
            DialogUtil.showWarning("Masuk dulu", "Kamu harus masuk untuk mengedit proyek.");
            return;
        }
        if (tabell == null) return;
        Kategori selectedKategori = tabell.getSelectionModel().getSelectedItem();
        if (selectedKategori != null) {
            if (selectedKategori.getUserId() != this.currentUserId) {
                DialogUtil.showError("Tidak bisa mengedit proyek", "Proyek ini milik akun lain.");
                return;
            }
            bukaFormKategori(selectedKategori, "Edit Proyek");
        } else {
            DialogUtil.showWarning("Pilih proyek dulu", "Klik proyek yang ingin diedit di tabel, lalu tekan Edit.");
        }
    }

    private void bukaFormKategori(Kategori kategoriToEdit, String windowTitle) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(FXML_PATH_PREFIX + "formkategori.fxml"));
            Parent root = loader.load();

            FormKategoriController controller = loader.getController();
            controller.initData(kategoriDao, this, kategoriToEdit);

            Stage stage = new Stage();
            stage.initStyle(StageStyle.UNDECORATED);
            stage.setTitle(windowTitle);
            stage.initModality(Modality.APPLICATION_MODAL);
            if (tabell != null && tabell.getScene() != null && tabell.getScene().getWindow() != null) {
                stage.initOwner(tabell.getScene().getWindow());
            } else if (btnHome != null && btnHome.getScene() != null && btnHome.getScene().getWindow() != null){
                stage.initOwner(btnHome.getScene().getWindow());
            }
            stage.setScene(new Scene(root));
            stage.showAndWait();
        } catch (Exception e) {
            AppLog.error("Gagal membuka form proyek", e);
            DialogUtil.showFailure("Form proyek tidak bisa dibuka");
        }
    }

    @FXML
    private void handleHapusKategori() {
        if (this.currentUserId == -1) {
            DialogUtil.showWarning("Masuk dulu", "Kamu harus masuk untuk menghapus proyek.");
            return;
        }
        if (tabell == null) return;
        Kategori selectedKategori = tabell.getSelectionModel().getSelectedItem();
        if (selectedKategori != null) {
            if (selectedKategori.getUserId() != this.currentUserId) {
                DialogUtil.showError("Tidak bisa menghapus proyek", "Proyek ini milik akun lain.");
                return;
            }

            int jumlahTugas = 0;
            try {
                jumlahTugas = new com.rplbo.ukdw.todolistfix.dao.TaskDAOManager()
                        .getTasksByKategoriIdAndUserId(selectedKategori.getId(), this.currentUserId).size();
            } catch (SQLException e) {
                AppLog.error("Gagal menghitung tugas proyek", e);
            }
            String pesan = "\"" + selectedKategori.getNamaKategori() + "\" dihapus permanen dan tidak bisa dikembalikan.";
            if (jumlahTugas > 0) {
                pesan += "\n\n" + jumlahTugas + " tugas di proyek ini tidak ikut terhapus. Tugasnya akan tampil sebagai \"tanpa proyek\".";
            }
            if (!DialogUtil.showDanger("Hapus proyek?", pesan, "Hapus proyek")) return;
            try {
                if (!kategoriDao.deleteKategori(selectedKategori.getId(), this.currentUserId)) {
                    DialogUtil.showError("Proyek tidak terhapus", "Proyek ini mungkin sudah dihapus.");
                }
                loadKategoriData();
            } catch (SQLException e) {
                AppLog.error("Gagal menghapus proyek", e);
                DialogUtil.showFailure("Proyek tidak terhapus");
            }
        } else {
            DialogUtil.showWarning("Pilih proyek dulu", "Klik proyek yang ingin dihapus di tabel, lalu tekan Hapus.");
        }
    }

    public void refreshTampilanKategori() {
        loadKategoriData();
    }

    @FXML private void handleAgentClick(javafx.scene.input.MouseEvent event) { ShellSupport.agent(); }

    @FXML private void handleLogClick(javafx.scene.input.MouseEvent event) { ShellSupport.activity(); }
}
