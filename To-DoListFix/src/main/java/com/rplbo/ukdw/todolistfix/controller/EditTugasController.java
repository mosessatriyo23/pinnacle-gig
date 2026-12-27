package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.dao.TaskDAOManager;
import com.rplbo.ukdw.todolistfix.dao.TaskDao;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.util.AiService;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.net.URL;
import java.sql.SQLException;
import java.util.List;
import java.util.ResourceBundle;

public class EditTugasController implements Initializable {

    @FXML private TextField judulEditField;
    @FXML private TextArea deskripsiEditArea;
    @FXML private ComboBox<Kategori> kategoriEditComboBox;
    @FXML private CheckBox prioritasEditCheckBox;
    @FXML private DatePicker deadlineDateEditPicker;
    @FXML private TextField estimasiEditField;
    @FXML private Button simpanEditButton;
    @FXML private Button batalEditButton;

    // AI fields
    @FXML private Label lblAiResultEdit;
    @FXML private Button btnAiSuggestEdit;

    private com.rplbo.ukdw.todolistfix.model.Task taskToEdit;
    private int currentUserId;
    private TaskDao taskDao;
    private KategoriDao kategoriDao;

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        this.taskDao = new TaskDAOManager();
        this.kategoriDao = new KategoriDAOManager();
        DateInput.prepare(deadlineDateEditPicker);
    }

    /** Menampilkan form edit dan menunggu sampai ditutup. */
    static void open(com.rplbo.ukdw.todolistfix.model.Task task, int userId, Window owner) {
        try {
            FXMLLoader loader = new FXMLLoader(ToDoListApplication.class.getResource("edittugas.fxml"));
            Parent root = loader.load();
            loader.<EditTugasController>getController().setTaskToEdit(task, userId);
            Stage stage = new Stage(StageStyle.UNDECORATED);
            stage.setTitle("Edit Tugas: " + task.getJudul());
            stage.setScene(new Scene(root));
            stage.initModality(Modality.WINDOW_MODAL);
            stage.initOwner(owner);
            stage.showAndWait();
        } catch (Exception e) {
            AppLog.error("Gagal membuka form edit tugas", e);
            DialogUtil.showFailure("Form edit tugas tidak bisa dibuka");
        }
    }

    public void setTaskToEdit(com.rplbo.ukdw.todolistfix.model.Task task, int userId) {
        this.taskToEdit = task;
        this.currentUserId = userId;

        if (task != null) {
            judulEditField.setText(task.getJudul());
            deskripsiEditArea.setText(task.getDeskripsi());
            prioritasEditCheckBox.setSelected(task.isPrioritas());
            if (estimasiEditField != null) {
                Double est = task.getEstimasiJam();
                estimasiEditField.setText(est == null ? "" : (est == Math.rint(est) ? String.valueOf(est.intValue()) : String.valueOf(est).replace('.', ',')));
            }

            if (task.getDeadline() != null) {
                deadlineDateEditPicker.setValue(task.getDeadline().toLocalDate());
            } else {
                deadlineDateEditPicker.setValue(null);
            }

            loadKategoriComboBox();

            if (task.getKategoriId() != null && kategoriEditComboBox.getItems() != null) {
                for (Kategori k : kategoriEditComboBox.getItems()) {
                    if (k.getId() == task.getKategoriId()) {
                        kategoriEditComboBox.setValue(k);
                        break;
                    }
                }
            }
        } else {
            closeWindow();
        }
    }

    // ===== AI FEATURE =====

    @FXML
    private void handleAiSuggestEdit(ActionEvent event) {
        String judul = judulEditField.getText().trim();
        String deskripsi = deskripsiEditArea.getText().trim();

        if (judul.isEmpty()) {
            if (lblAiResultEdit != null) {
                lblAiResultEdit.setText("⚠️ Isi judul tugas terlebih dahulu.");
            }
            return;
        }

        if (lblAiResultEdit != null) {
            lblAiResultEdit.setText("⏳ AI sedang menganalisis perubahan...");
        }

        if (btnAiSuggestEdit != null) {
            btnAiSuggestEdit.setDisable(true);
        }

        String deadline = deadlineDateEditPicker.getValue() != null
                ? deadlineDateEditPicker.getValue().toString()
                : "";

        Task<String> aiTask = new Task<>() {
            @Override
            protected String call() {
                return AiService.suggestTask(judul, deskripsi);
            }
        };

        aiTask.setOnSucceeded(e -> {
            if (lblAiResultEdit != null) {
                lblAiResultEdit.setText(aiTask.getValue());
            }

            if (btnAiSuggestEdit != null) {
                btnAiSuggestEdit.setDisable(false);
            }
        });

        aiTask.setOnFailed(e -> {
            if (lblAiResultEdit != null) {
                lblAiResultEdit.setText("⚠️ " + AiService.errorMessage(aiTask.getException()));
            }

            if (btnAiSuggestEdit != null) {
                btnAiSuggestEdit.setDisable(false);
            }
        });

        Thread thread = new Thread(aiTask);
        thread.setDaemon(true);
        thread.start();
    }

    // ===== EXISTING METHODS =====

    private void loadKategoriComboBox() {
        if (this.currentUserId == -1) {
            kategoriEditComboBox.setDisable(true);
            return;
        }

        try {
            List<Kategori> kategoriUser =
                    kategoriDao.getKategoriByUserId(this.currentUserId);

            if (kategoriUser != null) {
                kategoriEditComboBox.setItems(
                        FXCollections.observableArrayList(kategoriUser)
                );
            } else {
                kategoriEditComboBox.setItems(
                        FXCollections.emptyObservableList()
                );
            }

        } catch (SQLException e) {
            AppLog.error("Gagal memuat daftar proyek", e);
            DialogUtil.showFailure("Daftar proyek tidak bisa dimuat");
        }
    }

    @FXML
    private void handleSimpanEdit(ActionEvent event) {
        if (taskToEdit == null) return;
        TaskForm form = new TaskForm(judulEditField.getText(), deskripsiEditArea.getText(), deadlineDateEditPicker.getValue(),
                kategoriEditComboBox.getValue(), !kategoriEditComboBox.getItems().isEmpty(),
                estimasiEditField.getText(), prioritasEditCheckBox.isSelected());
        try {
            form.applyTo(taskToEdit);
        } catch (TaskForm.InvalidException e) {
            DialogUtil.showWarning("Periksa isian", e.getMessage());
            (switch (e.field()) {
                case JUDUL -> judulEditField;
                case DEADLINE -> deadlineDateEditPicker;
                case PROYEK -> kategoriEditComboBox;
                case ESTIMASI -> estimasiEditField;
            }).requestFocus();
            return;
        }

        try {
            if (taskDao.updateTask(taskToEdit)) {
                DialogUtil.showSuccess("Tugas diperbarui", "\"" + taskToEdit.getJudul() + "\" sudah tersimpan.");
                closeWindow();
            } else {
                DialogUtil.showError("Tugas tidak tersimpan", "Tugas ini mungkin sudah dihapus.");
            }
        } catch (SQLException e) {
            AppLog.error("Gagal menyimpan perubahan tugas", e);
            DialogUtil.showFailure("Tugas tidak tersimpan");
        }
    }

    @FXML
    private void handleBatalEdit(ActionEvent event) {
        closeWindow();
    }

    private void closeWindow() {
        if (batalEditButton != null && batalEditButton.getScene() != null) {
            Stage stage = (Stage) batalEditButton.getScene().getWindow();
            stage.close();
        } else if (simpanEditButton != null && simpanEditButton.getScene() != null) {
            Stage stage = (Stage) simpanEditButton.getScene().getWindow();
            stage.close();
        }
    }
}
