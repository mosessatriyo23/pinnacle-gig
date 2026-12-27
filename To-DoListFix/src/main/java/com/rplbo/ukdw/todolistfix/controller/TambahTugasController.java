package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.ToDoListApplication;

import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.dao.TaskDao;
import com.rplbo.ukdw.todolistfix.dao.TaskDAOManager;
import com.rplbo.ukdw.todolistfix.util.AiService;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.event.ActionEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import javafx.scene.Node;


import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;

public class TambahTugasController {

    @FXML private Label lblname;
    @FXML private ImageView imguser;
    @FXML private TextField txtJudulTugas;
    @FXML private TextArea txtDeskripsiTugas;
    @FXML private ComboBox<Kategori> kategoriComboBox;
    @FXML private CheckBox chkPrioritas;
    @FXML private Button btnSmp1;
    @FXML private Button btnKembali;
    @FXML private DatePicker pickDL;
    @FXML private TextField txtEstimasiJam;
    @FXML private HBox btnHome;
    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;

    // AI fields
    @FXML private Label lblAiResult;
    @FXML private Label lblAiPriority;
    @FXML private Button btnAiSuggest;
    @FXML private Button btnAiApplyPriority;

    /** Saran prioritas terakhir yang sah; null bila belum ada. */
    private Boolean suggestedPriority;
    private TaskDao taskDao;
    private int loggedInUserId = -1;
    private KategoriDao kategoriDao;
    private ObservableList<Kategori> observableDaftarKategori;

    @FXML
    public void initialize() {
        this.taskDao = new TaskDAOManager();
        this.loggedInUserId = SessionHelper.getUserId();
        DateInput.prepare(pickDL);

        if (this.loggedInUserId == -1) {
            lblname.setText("Tamu");
            btnSmp1.setDisable(true);
        } else {
            String username = getUsernameFromDatabase(this.loggedInUserId);
            lblname.setText(username != null ? username : "Pengguna");
            btnSmp1.setDisable(false);
        }

        startClockThread();
        kategoriDao = new KategoriDAOManager();
        observableDaftarKategori = FXCollections.observableArrayList();
        kategoriComboBox.setItems(observableDaftarKategori);
        configureKategoriComboBox();
        loadKategoriToComboBox();
    }

    // ===== AI FEATURE =====

    @FXML
    private void handleAiSuggest(ActionEvent event) {
        String judul = txtJudulTugas.getText().trim();
        String deskripsi = txtDeskripsiTugas.getText().trim();

        if (judul.isEmpty()) {
            if (lblAiResult != null) lblAiResult.setText("⚠️ Isi judul tugas terlebih dahulu agar AI bisa memberi saran.");
            return;
        }

        if (lblAiResult != null) lblAiResult.setText("⏳ AI sedang menganalisis...");
        if (btnAiSuggest != null) btnAiSuggest.setDisable(true);
        setSuggestedPriority(null);
        if (lblAiPriority != null) lblAiPriority.setText("Menunggu saran AI…");

        String deadline = pickDL.getValue() != null ? pickDL.getValue().toString() : "";

        javafx.concurrent.Task<String[]> aiTask = new javafx.concurrent.Task<>() {
            @Override
            protected String[] call() {
                String suggestion = AiService.suggestTask(judul, deskripsi);
                String priority = AiService.suggestPriority(judul, deskripsi, deadline);

                return new String[]{
                        suggestion,
                        priority
                };
            }
        };

        aiTask.setOnSucceeded(e -> {
            String[] results = aiTask.getValue();
            if (lblAiResult != null) lblAiResult.setText(results[0]);
            if (lblAiPriority != null) lblAiPriority.setText(results[1]);
            setSuggestedPriority(AiService.parsePriority(results[1]).orElse(null));
            if (btnAiSuggest != null) btnAiSuggest.setDisable(false);
        });

        aiTask.setOnFailed(e -> {
            if (lblAiResult != null) lblAiResult.setText("⚠️ " + AiService.errorMessage(aiTask.getException()));
            if (lblAiPriority != null) lblAiPriority.setText("Belum ada saran prioritas.");
            if (btnAiSuggest != null) btnAiSuggest.setDisable(false);
        });

        Thread thread = new Thread(aiTask);
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void handleAiApplyPriority(ActionEvent event) {
        if (suggestedPriority != null) chkPrioritas.setSelected(suggestedPriority);
    }

    private void setSuggestedPriority(Boolean priority) {
        suggestedPriority = priority;
        if (btnAiApplyPriority != null) btnAiApplyPriority.setDisable(priority == null);
    }

    // ===== EXISTING METHODS =====

    private void startClockThread() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);
    }

    private void configureKategoriComboBox() {
        kategoriComboBox.setCellFactory(listView -> new ListCell<Kategori>() {
            @Override
            protected void updateItem(Kategori item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getNamaKategori());
            }
        });
        kategoriComboBox.setButtonCell(new ListCell<Kategori>() {
            @Override
            protected void updateItem(Kategori item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getNamaKategori());
            }
        });
    }

    @FXML
    private void handleSimpan(ActionEvent event) {
        if (loggedInUserId == -1) return; // tombolnya nonaktif
        TaskForm form = new TaskForm(txtJudulTugas.getText(), txtDeskripsiTugas.getText(), pickDL.getValue(),
                kategoriComboBox.getValue(), !observableDaftarKategori.isEmpty(),
                txtEstimasiJam.getText(), chkPrioritas.isSelected());
        Task newTask = new Task();
        newTask.setIdUser(loggedInUserId);
        newTask.setProgress("Belum Selesai");
        try {
            form.applyTo(newTask);
        } catch (TaskForm.InvalidException e) {
            DialogUtil.showWarning("Periksa isian", e.getMessage());
            (switch (e.field()) {
                case JUDUL -> txtJudulTugas;
                case DEADLINE -> pickDL;
                case PROYEK -> kategoriComboBox;
                case ESTIMASI -> txtEstimasiJam;
            }).requestFocus();
            return;
        }

        try {
            if (taskDao.addTask(newTask)) {
                DialogUtil.showSuccess("Tugas ditambahkan", "\"" + newTask.getJudul() + "\" sudah tersimpan.");
                handleKembali(event);
            } else {
                DialogUtil.showFailure("Tugas tidak tersimpan");
            }
        } catch (SQLException e) {
            AppLog.error("Gagal menyimpan tugas", e);
            DialogUtil.showFailure("Tugas tidak tersimpan");
        }
    }

    private void loadKategoriToComboBox() {
        if (this.loggedInUserId == -1) {
            observableDaftarKategori.clear();
            kategoriComboBox.setPromptText("Masuk dulu untuk memilih proyek");
            return;
        }
        try {
            List<Kategori> kategoriUser = kategoriDao.getKategoriByUserId(this.loggedInUserId);
            if (kategoriUser != null) {
                observableDaftarKategori.setAll(kategoriUser);
            } else {
                observableDaftarKategori.clear();
            }
            if (observableDaftarKategori.isEmpty()) {
                kategoriComboBox.setPromptText("Belum ada proyek");
            } else {
                kategoriComboBox.setPromptText("Pilih Proyek");
            }
        } catch (SQLException e) {
            AppLog.error("Gagal memuat daftar proyek", e);
            DialogUtil.showFailure("Daftar proyek tidak bisa dimuat");
        }
    }

    private String getUsernameFromDatabase(int idUser) {
        String query = "SELECT username FROM users WHERE id = ?";
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, idUser);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getString("username");
            }
        } catch (SQLException e) {
            AppLog.error("Gagal membaca proyek", e);
        }
        return null;
    }

    @FXML
    private void handleKembali(ActionEvent event) {
        try {
            loadSceneFromEvent("/com/rplbo/ukdw/todolistfix/semuatugas.fxml", event);
        } catch (IOException e) {
            AppLog.error("Gagal kembali ke Semua Tugas", e);
            DialogUtil.showFailure("Halaman tidak bisa dibuka");
        }
    }

    private void loadSceneFromEvent(String fxmlPath, ActionEvent event) throws IOException {
        loadSceneFromNode(fxmlPath, (Node) event.getSource());
    }
    private void loadSceneFromEvent(String fxmlPath, MouseEvent event) throws IOException {
        loadSceneFromNode(fxmlPath, (Node) event.getSource());
    }

    private void loadSceneFromNode(String fxmlPath, Node node) throws IOException {
        URL fxmlUrl = getClass().getResource(fxmlPath);
        if (fxmlUrl == null) throw new IOException("Tampilan tidak ditemukan: " + fxmlPath);
        Parent root = FXMLLoader.load(fxmlUrl);
        Stage stage = (Stage) node.getScene().getWindow();
        if (stage != null) stage.getScene().setRoot(root);
    }

    @FXML private void handleHomeClick(MouseEvent event) throws IOException { loadSceneFromEvent("/com/rplbo/ukdw/todolistfix/todolist.fxml", event); }
    @FXML private void handleSemuaTugasClick(MouseEvent event) throws IOException { loadSceneFromEvent("/com/rplbo/ukdw/todolistfix/semuatugas.fxml", event); }
    @FXML private void handleKategoriClick(MouseEvent event) throws IOException { loadSceneFromEvent("/com/rplbo/ukdw/todolistfix/kategori.fxml", event); }
    @FXML private void handlePrioritasClick(MouseEvent event) throws IOException { loadSceneFromEvent("/com/rplbo/ukdw/todolistfix/prioritas.fxml", event); }
    @FXML private void handleLogoutClick(MouseEvent event) throws IOException {
        SessionHelper.clearUserId(); AgentSession.clear();
        loadSceneFromEvent("/com/rplbo/ukdw/todolistfix/login.fxml", event);
    }

    @FXML private void handleAgentClick(javafx.scene.input.MouseEvent event) { ShellSupport.agent(); }

    @FXML private void handleLogClick(javafx.scene.input.MouseEvent event) { ShellSupport.activity(); }
}
