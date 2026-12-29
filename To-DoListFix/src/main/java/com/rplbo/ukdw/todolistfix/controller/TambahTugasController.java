package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;

import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.dao.TaskDao;
import com.rplbo.ukdw.todolistfix.dao.TaskDAOManager;
import com.rplbo.ukdw.todolistfix.util.AiService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.event.ActionEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;


import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;

public class TambahTugasController {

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

    /** Proyek asal untuk form yang sedang dibuka lewat {@link #open}; null bila dibuka dari Semua Tugas. */
    private static Integer opening;
    private Integer fromProject;

    /** Membuka form dengan proyek ini sudah terpilih. Setelah disimpan atau dibatalkan, kembali ke proyeknya. */
    static void open(int projectId) {
        opening = projectId;
        ShellSupport.newTask();
        opening = null;
    }

    @FXML
    public void initialize() {
        this.taskDao = new TaskDAOManager();
        this.loggedInUserId = SessionHelper.getUserId();
        DateInput.prepare(pickDL);

        btnSmp1.setDisable(this.loggedInUserId == -1);

        startClockThread();
        kategoriDao = new KategoriDAOManager();
        observableDaftarKategori = FXCollections.observableArrayList();
        kategoriComboBox.setItems(observableDaftarKategori);
        configureKategoriComboBox();
        loadKategoriToComboBox();
        fromProject = opening;
        if (fromProject != null) {
            observableDaftarKategori.stream().filter(k -> k.getId() == fromProject).findFirst().ifPresent(kategoriComboBox::setValue);
        }
    }

    // ===== AI FEATURE =====

    @FXML
    private void handleAiSuggest(ActionEvent event) {
        String judul = txtJudulTugas.getText().trim();
        String deskripsi = txtDeskripsiTugas.getText().trim();

        if (judul.isEmpty()) {
            if (lblAiResult != null) lblAiResult.setText("⚠ Isi judul tugas terlebih dahulu agar AI bisa memberi saran.");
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
            if (lblAiResult != null) lblAiResult.setText("⚠ " + AiService.errorMessage(aiTask.getException()));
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

    @FXML
    private void handleKembali(ActionEvent event) {
        if (fromProject != null) {
            ProjectController.open(fromProject);
            return;
        }
        ShellSupport.tasks();
    }

    @FXML private void handleHomeClick(MouseEvent event) { ShellSupport.home(); }
    @FXML private void handleSemuaTugasClick(MouseEvent event) { ShellSupport.tasks(); }
    @FXML private void handleKategoriClick(MouseEvent event) { ShellSupport.categories(); }
    @FXML private void handlePrioritasClick(MouseEvent event) { ShellSupport.priorities(); }
    @FXML private void handleLogoutClick(MouseEvent event) { ShellSupport.logout(); }
    @FXML private void handleExitClick(MouseEvent event) { ShellSupport.exit(); }

    @FXML private void handleAgentClick(javafx.scene.input.MouseEvent event) { ShellSupport.agent(); }

    @FXML private void handleLogClick(javafx.scene.input.MouseEvent event) { ShellSupport.activity(); }
}
