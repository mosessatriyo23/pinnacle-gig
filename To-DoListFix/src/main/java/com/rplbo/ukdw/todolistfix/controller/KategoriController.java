package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.ProjectStatus;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;


import java.net.URL;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.ResourceBundle;

public class KategoriController implements Initializable {

    /** Lebar tabel yang cukup untuk kolom deskripsi tanpa memotong nama proyek. */
    private static final double DESCRIPTION_WIDTH = 1000;

    @FXML private TableView<Kategori> tabell;
    @FXML private TableColumn<Kategori, Void> no;
    @FXML private TableColumn<Kategori, String> namaKategori;
    @FXML private TableColumn<Kategori, String> deskripsi;
    @FXML private TableColumn<Kategori, String> statusKolom;
    @FXML private TableColumn<Kategori, String> tugasKolom;
    @FXML private TableColumn<Kategori, String> klienKolom;
    @FXML private TableColumn<Kategori, String> feeKolom;

    private ObservableList<Kategori> observableDaftarKategori = FXCollections.observableArrayList();
    private KategoriDao kategoriDao;

    @FXML private HBox btnHome;
    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblJumlahKategori;

    @FXML private Label lblTotalFee;
    @FXML private Label lblBelumLunas;
    @FXML private Label lblTugasSelesai;
    @FXML private HBox papan;
    @FXML private ToggleButton btnPapan;
    @FXML private ToggleButton btnDaftar;

    private int currentUserId;


    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        this.kategoriDao = new KategoriDAOManager();

        tabell.setItems(observableDaftarKategori);
        this.currentUserId = SessionHelper.getUserId();

        configureTableColumns();
        pasangPilihanTampilan();
        tabell.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> ProjectBoard.select(papan, now));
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
                    c.getValue().getFee() == null ? "-" : ProjectBoard.rupiah(c.getValue().getFee())));
        }

        namaKategori.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String name, boolean empty) {
                super.updateItem(name, empty);
                Kategori project = empty || getTableRow() == null ? null : getTableRow().getItem();
                setText(empty ? null : name);
                String description = project == null || project.getDeskripsi() == null ? "" : project.getDeskripsi().trim();
                setTooltip(project == null ? null : new Tooltip(description.isEmpty() ? name : name + "\n" + description));
            }
        });
        // Di layar sempit ruangnya diberikan ke nama proyek; deskripsinya tetap ada di tooltip nama.
        deskripsi.setVisible(false);
        tabell.widthProperty().addListener((o, was, width) -> deskripsi.setVisible(width.doubleValue() >= DESCRIPTION_WIDTH));
        ProjectController.badge(statusKolom, k -> k.getStatus().label(), ProjectController::badgeStyle);
        tugasKolom.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getJumlahTugas() == 0 ? "-"
                : c.getValue().getJumlahTugasSelesai() + " dari " + c.getValue().getJumlahTugas()));

        tabell.setRowFactory(table -> {
            TableRow<Kategori> row = new TableRow<>();
            row.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) ProjectController.open(row.getItem().getId());
            });
            return row;
        });
        tabell.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != KeyCode.ENTER || tabell.getSelectionModel().getSelectedItem() == null) return;
            e.consume();
            handleBukaKategori();
        });
    }

    @FXML private void handleExitClick(MouseEvent event) {
        ToDoListApplication.requestExit();
    }

    @FXML private void handleLogoutClick(MouseEvent event) {
        ShellSupport.logout();
    }

    private void pasangPilihanTampilan() {
        ToggleGroup views = new ToggleGroup();
        views.getToggles().addAll(btnPapan, btnDaftar);
        views.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) was.setSelected(true); // selalu ada satu tampilan yang dipilih
            else tampilkan();
        });
    }

    private void tampilkan() {
        // Tabel juga yang menampilkan pesan bila belum ada proyek atau datanya gagal dimuat.
        boolean table = btnDaftar.isSelected() || observableDaftarKategori.isEmpty();
        tabell.setVisible(table);
        tabell.setManaged(table);
        papan.setVisible(!table);
        papan.setManaged(!table);
    }

    private void loadKategoriData() {
        muatProyek();
        List<Kategori> projects = observableDaftarKategori;
        lblJumlahKategori.setText(String.valueOf(projects.size()));
        lblTotalFee.setText(ProjectBoard.rupiah(totalFee(projects, false)));
        lblBelumLunas.setText(ProjectBoard.rupiah(totalFee(projects, true)));
        lblTugasSelesai.setText(projects.stream().mapToInt(Kategori::getJumlahTugasSelesai).sum()
                + " dari " + projects.stream().mapToInt(Kategori::getJumlahTugas).sum());
        ProjectBoard.show(papan, projects, tabell.getSelectionModel()::select, k -> ProjectController.open(k.getId()));
        tampilkan();
    }

    private static long totalFee(List<Kategori> projects, boolean unpaidOnly) {
        return projects.stream().filter(k -> k.getFee() != null && !(unpaidOnly && k.getStatus() == ProjectStatus.LUNAS))
                .mapToLong(Kategori::getFee).sum();
    }

    private void muatProyek() {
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

    private void startClock() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);
    }

    @FXML private void handleSemuaTugasClick(MouseEvent event) { ShellSupport.tasks(); }
    @FXML private void handleHomeClick(MouseEvent event) { ShellSupport.home(); }
    @FXML private void handleKategoriClick(MouseEvent event) { loadKategoriData(); }
    @FXML private void handlePrioritasClick(MouseEvent event) { ShellSupport.priorities(); }


    @FXML
    private void handleTambahKategori() {
        if (this.currentUserId == -1) {
            DialogUtil.showWarning("Masuk dulu", "Kamu harus masuk untuk menambah proyek.");
            return;
        }
        FormKategoriController.open(btnHome.getScene().getWindow(), null, this::loadKategoriData);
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
            FormKategoriController.open(btnHome.getScene().getWindow(), selectedKategori, this::loadKategoriData);
        } else {
            DialogUtil.showWarning("Pilih proyek dulu", "Klik proyek yang ingin diedit, lalu tekan Edit.");
        }
    }

    @FXML
    private void handleBukaKategori() {
        Kategori selected = tabell.getSelectionModel().getSelectedItem();
        if (selected == null) DialogUtil.showWarning("Pilih proyek dulu", "Klik proyek yang ingin dibuka, lalu tekan Buka proyek.");
        else ProjectController.open(selected.getId());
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
            DialogUtil.showWarning("Pilih proyek dulu", "Klik proyek yang ingin dihapus, lalu tekan Hapus.");
        }
    }

    @FXML private void handleAgentClick(javafx.scene.input.MouseEvent event) { ShellSupport.agent(); }

    @FXML private void handleLogClick(javafx.scene.input.MouseEvent event) { ShellSupport.activity(); }
}
