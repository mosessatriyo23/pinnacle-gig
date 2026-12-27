package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.dao.TaskDao;
import com.rplbo.ukdw.todolistfix.dao.TaskDAOManager;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.beans.property.SimpleStringProperty;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.event.ActionEvent;
import javafx.stage.StageStyle;

import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Consumer;

public class SemuaTugasController implements Initializable, SearchableController {

    @FXML private TableView<Task> tabell;
    @FXML private TableColumn<Task, Integer> no;
    @FXML private TableColumn<Task, String> judulTugas;
    @FXML private TableColumn<Task, String> deskripsi;
    @FXML private TableColumn<Task, String> deadline;
    @FXML private TableColumn<Task, String> status;
    @FXML private TableColumn<Task, Void> kolomAksiSelesai;
    @FXML private TableColumn<Task, Void> edit;
    @FXML private TableColumn<Task, Void> hapus;

    @FXML private Button btnTambahTugas;
    @FXML private HBox btnHome;
    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblname;
    @FXML private ToggleButton btnAktif;
    @FXML private ToggleButton btnArsip;
    @FXML private HBox undoBar;
    @FXML private Label lblUndo;
    @FXML private Label lblPageTitle;
    @FXML private TextField searchFieldSemuaTugas;

    private TaskDao taskDao;
    private int currentidUser = -1;
    private ObservableList<Task> taskList;
    private FilteredList<Task> filteredTasksList;
    private int finishedCount;
    private boolean loadFailed;
    /** Tugas yang baru ditandai selesai, untuk tombol Urungkan. */
    private Task lastFinished;
    private String initialSearchQuery = "";

    @Override
    public void initializeWithSearchQuery(String query) {
        this.initialSearchQuery = (query == null) ? "" : query.trim();

        if (lblPageTitle != null) {
            lblPageTitle.setText(this.initialSearchQuery.isEmpty() ? "Semua Tugas" : "Hasil Pencarian: \"" + this.initialSearchQuery + "\"");
        }
        if (searchFieldSemuaTugas != null) {
            searchFieldSemuaTugas.setText(this.initialSearchQuery);
        }
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        this.taskDao = new TaskDAOManager();
        this.taskList = FXCollections.observableArrayList();
        this.filteredTasksList = new FilteredList<>(this.taskList, task -> true);

        if (tabell != null) {
            tabell.setItems(this.filteredTasksList);
        } else {
            AppLog.warn("Tabel tugas tidak ditemukan di semuatugas.fxml");
            showAlert(Alert.AlertType.ERROR, "FXML Error", "Komponen tabel utama (tabell) gagal dimuat.");
            return;
        }

        ToggleGroup view = new ToggleGroup();
        view.getToggles().addAll(btnAktif, btnArsip);
        view.selectToggle(btnAktif);
        view.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                view.selectToggle(was); // selalu ada satu tampilan yang terpilih
            } else if (was != null) {
                showUndo(null);
                loadTugas();
            }
        });

        this.currentidUser = SessionHelper.getUserId();
        if (this.currentidUser != -1) {
            String username = getUsernameFromDatabase(this.currentidUser);
            if (lblname != null) lblname.setText(username != null ? username : "User");
            tabell.setDisable(false);
            loadTugas();
        } else {
            if (lblname != null) lblname.setText("Guest");
            tabell.setDisable(true);
            loadTugas();
        }

        configureTableColumns();
        setupActionButtons();

        applyFilter(this.initialSearchQuery);

        if (searchFieldSemuaTugas != null) {
            searchFieldSemuaTugas.textProperty().addListener((observable, oldValue, newValue) -> {
                applyFilter(newValue);
            });
        }
        startClockThread();
    }

    @FXML private void handleExitClick(MouseEvent event) {
        ToDoListApplication.requestExit();
    }

    @FXML private void handleLogoutClick(MouseEvent event) {
        SessionHelper.clearUserId(); AgentSession.clear();
        try {
            ToDoListApplication.setRoot("login", "Login", false);
        } catch (IOException e) {
            AppLog.error("Gagal kembali ke halaman login", e);
            showAlert(Alert.AlertType.ERROR, "Logout Error", "Gagal kembali ke halaman login.");
        }
    }

    private void setupActionButtons() {
        setupEditAndDeleteButtons();
        setupKolomSelesai();
    }

    private void setupKolomSelesai() {
        if (kolomAksiSelesai == null) {
            AppLog.warn("Kolom selesai tidak ditemukan di semuatugas.fxml");
            return;
        }
        kolomAksiSelesai.setCellFactory(param -> new TableCell<Task, Void>() {
            private final Button btnSelesaikan = rowButton("Selesai", "btn-success", SemuaTugasController.this::konfirmasiSelesai);
            private final Button btnKembalikan = rowButton("Kembalikan", "btn-ghost",
                    task -> ubahProgress(task, "Belum Selesai", "mengembalikan tugas"));

            private Button rowButton(String text, String styleClass, Consumer<Task> action) {
                Button button = new Button(text);
                button.setMnemonicParsing(false);
                button.setMinWidth(Region.USE_PREF_SIZE); // jangan terpotong menjadi "Kembalik..."
                button.getStyleClass().addAll(styleClass, "btn-sm");
                button.setOnAction(event -> {
                    if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        action.accept(getTableView().getItems().get(getIndex()));
                    }
                });
                return button;
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btnArsip.isSelected() ? btnKembalikan : btnSelesaikan);
            }
        });
    }

    private void konfirmasiSelesai(Task task) {
        if (!DialogUtil.showConfirm("Tandai selesai?", "\"" + task.getJudul()
                + "\" akan pindah ke Arsip selesai. Kamu bisa mengembalikannya kapan saja.")) return;
        if (ubahProgress(task, "Selesai", "menandai tugas selesai")) showUndo(task);
    }

    @FXML
    private void handleUndoSelesai() {
        Task task = lastFinished;
        if (task == null) return;
        // task masih menyimpan progress sebelum ditandai selesai.
        ubahProgress(task, task.getProgress() != null ? task.getProgress() : "Belum Selesai", "mengembalikan tugas");
    }

    /** @param action untuk pesan gagal, misalnya "mengembalikan tugas". */
    private boolean ubahProgress(Task task, String progress, String action) {
        try {
            if (taskDao.updateTaskProgress(task.getId(), progress, this.currentidUser)) {
                showUndo(null);
                loadTugas();
                return true;
            }
            showAlert(Alert.AlertType.ERROR, "Gagal", "Gagal " + action + ". Tugas ini mungkin sudah dihapus.");
        } catch (SQLException e) {
            AppLog.error("Gagal " + action, e);
            showAlert(Alert.AlertType.ERROR, "Gagal", "Gagal " + action + ". Coba lagi.");
        }
        return false;
    }

    /** Menampilkan "ditandai selesai — Urungkan" untuk tugas ini, atau menyembunyikannya bila null. */
    private void showUndo(Task finished) {
        lastFinished = finished;
        undoBar.setVisible(finished != null);
        undoBar.setManaged(finished != null);
        if (finished != null) lblUndo.setText("\"" + finished.getJudul() + "\" ditandai selesai.");
    }

    private void applyFilter(String query) {
        String lowerCaseFilter = (query == null) ? "" : query.toLowerCase().trim();

        if (this.filteredTasksList == null) {
            return;
        }

        this.filteredTasksList.setPredicate(task -> {
            if (task == null) return false;

            if (lowerCaseFilter.isEmpty()) {
                return true;
            }
            boolean titleMatch = false;
            if (task.getJudul() != null) {
                titleMatch = task.getJudul().toLowerCase().contains(lowerCaseFilter);
            }
            return titleMatch;
        });

        updatePlaceholder();
    }

    /** Tabel kosong bisa berarti beberapa hal; jelaskan yang mana dan apa langkah berikutnya. */
    private void updatePlaceholder() {
        String query = searchFieldSemuaTugas != null ? searchFieldSemuaTugas.getText().trim() : initialSearchQuery;
        String text;
        if (currentidUser == -1) {
            text = "Masuk dulu untuk melihat tugas.";
        } else if (loadFailed) {
            text = "Tugas gagal dimuat. Buka ulang halaman ini untuk mencoba lagi.";
        } else if (!taskList.isEmpty()) {
            text = "Tidak ada tugas " + (btnArsip.isSelected() ? "selesai" : "aktif") + " dengan judul \"" + query + "\".";
        } else if (btnArsip.isSelected()) {
            text = "Belum ada tugas selesai. Tugas yang kamu tandai selesai akan muncul di sini.";
        } else if (finishedCount > 0) {
            text = "Semua tugas sudah selesai. Klik \"Tambah tugas\" untuk membuat yang baru.";
        } else {
            text = "Belum ada tugas. Klik \"Tambah tugas\" untuk memulai.";
        }
        tabell.setPlaceholder(new Label(text));
    }

    private void loadTugas() {
        List<Task> active = List.of();
        List<Task> finished = List.of();
        loadFailed = false;
        if (this.currentidUser != -1) {
            try {
                active = taskDao.getTaskByUser(this.currentidUser);
                finished = taskDao.getFinishedTasksByUserId(this.currentidUser);
            } catch (SQLException e) {
                AppLog.error("Gagal memuat daftar tugas", e);
                loadFailed = true;
            }
        }
        this.taskList.setAll(btnArsip.isSelected() ? finished : active);
        finishedCount = finished.size();
        btnAktif.setText("Tugas aktif (" + active.size() + ")");
        btnArsip.setText("Arsip selesai (" + finishedCount + ")");
        updatePlaceholder();
    }

    private void configureTableColumns() {
        if (tabell == null) return;
        if (no != null) {
            no.setCellFactory(col -> new TableCell<Task, Integer>() {
                @Override
                protected void updateItem(Integer item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || getTableRow() == null || getTableRow().getIndex() < 0) setText(null);
                    else setText(String.valueOf(getTableRow().getIndex() + 1));
                }
            });
        }
        if (judulTugas != null) judulTugas.setCellValueFactory(new PropertyValueFactory<>("judul"));
        if (deskripsi != null) deskripsi.setCellValueFactory(new PropertyValueFactory<>("deskripsi"));
        if (deadline != null) {
            deadline.setCellValueFactory(cellData -> {
                Task task = cellData.getValue();
                if (task == null || task.getDeadline() == null) return new SimpleStringProperty("-");
                return new SimpleStringProperty(task.getDeadline().format(DateTimeFormatter.ofPattern("dd MMM yy HH:mm")));
            });
        }
        if (status != null) {
            status.setCellValueFactory(cellData -> {
                Task task = cellData.getValue();
                if (task == null) return new SimpleStringProperty("");
                return new SimpleStringProperty(task.isPrioritas() ? "Prioritas" : "Normal");
            });
            status.setCellFactory(col -> new TableCell<Task, String>() {
                private final Label badge = new Label();
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(null);
                    if (empty || item == null || item.isEmpty()) { setGraphic(null); return; }
                    badge.setText(item);
                    badge.getStyleClass().setAll("label", "badge", "Prioritas".equals(item) ? "badge-amber" : "badge-slate");
                    setGraphic(badge);
                }
            });
        }
    }

    private static Button iconButton(String svgPath, String tooltip, boolean danger) {
        javafx.scene.shape.SVGPath glyph = new javafx.scene.shape.SVGPath();
        glyph.setContent(svgPath);
        glyph.getStyleClass().add("btn-glyph");
        glyph.setScaleX(0.7);
        glyph.setScaleY(0.7);
        Button button = new Button();
        button.setGraphic(glyph);
        button.getStyleClass().add("btn-icon");
        if (danger) button.getStyleClass().add("btn-icon-danger");
        button.setTooltip(new Tooltip(tooltip));
        button.setAccessibleText(tooltip);
        return button;
    }

    private void setupEditAndDeleteButtons() {
        if (edit != null) {
            edit.setCellFactory(tc -> new TableCell<Task, Void>() {
                private final Button btn = iconButton("M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4", "Edit tugas", false);
                {
                    btn.setOnAction(e -> {
                        if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                            Task task = getTableView().getItems().get(getIndex());
                            editTask(task);
                        }
                    });
                }
                @Override protected void updateItem(Void item, boolean empty) { super.updateItem(item, empty); setGraphic(empty ? null : btn); }
            });
        }
        if (hapus != null) {
            hapus.setCellFactory(tc -> new TableCell<Task, Void>() {
                private final Button btn = iconButton("M4 7h16M9.5 7V4.5h5V7M6.5 7l1 13h9l1-13", "Hapus tugas", true);
                {
                    btn.setOnAction(e -> {
                        if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                            Task task = getTableView().getItems().get(getIndex());
                            hapusTugasDariDb(task);
                        }
                    });
                }
                @Override protected void updateItem(Void item, boolean empty) { super.updateItem(item, empty); setGraphic(empty ? null : btn); }
            });
        }
    }

    private void hapusTugasDariDb(Task task) {
        if (task == null || this.currentidUser == -1) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Yakin ingin menghapus tugas '" + task.getJudul() + "' secara permanen?", ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Konfirmasi Hapus Tugas");
        confirm.setHeaderText(null);
        confirm.showAndWait().ifPresent(response -> {
            if (response == ButtonType.YES) {
                try {
                    boolean success = taskDao.deleteTask(task.getId(), this.currentidUser);
                    if (success) {
                        if (task == lastFinished) showUndo(null);
                        loadTugas();
                        showAlert(Alert.AlertType.INFORMATION, "Sukses", "Tugas '" + task.getJudul() + "' berhasil dihapus.");
                    } else {
                        showAlert(Alert.AlertType.ERROR, "Gagal", "Gagal menghapus tugas dari database.");
                    }
                } catch (SQLException e) {
                    AppLog.error("Gagal menghapus tugas", e);
                    showAlert(Alert.AlertType.ERROR, "Database Error", "Gagal menghapus tugas: " + e.getMessage());
                }
            }
        });
    }

    private void editTask(Task task) {
        if (task == null) {
            showAlert(Alert.AlertType.WARNING, "Peringatan", "Tidak ada tugas yang dipilih untuk diedit.");
            return;
        }
        try {
            String fxmlPath = "/com/rplbo/ukdw/todolistfix/edittugas.fxml";
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Parent root = loader.load();

            EditTugasController editController = loader.getController();
            if (editController != null) {
                editController.setTaskToEdit(task, this.currentidUser);
            } else {
                AppLog.warn("Controller edittugas.fxml tidak ditemukan");
                showAlert(Alert.AlertType.ERROR, "Kesalahan Pemuatan Form", "Gagal memuat komponen form edit.");
                return;
            }

            Stage editStage = new Stage();
            editStage.initStyle(StageStyle.UNDECORATED);
            editStage.setTitle("Edit Tugas: " + task.getJudul());
            editStage.setScene(new Scene(root));
            editStage.initModality(Modality.WINDOW_MODAL);
            if (tabell != null && tabell.getScene() != null && tabell.getScene().getWindow() != null) {
                editStage.initOwner(tabell.getScene().getWindow());
            }
            editStage.showAndWait();

            loadTugas();

        } catch (IOException e) {
            AppLog.error("Gagal membuka form edit tugas", e);
            showAlert(Alert.AlertType.ERROR, "Kesalahan Pemuatan FXML", "Gagal membuka form edit tugas: " + e.getMessage());
        } catch (Exception e) {
            AppLog.error("Gagal membuka form edit tugas", e);
            showAlert(Alert.AlertType.ERROR, "Kesalahan Umum", "Terjadi kesalahan tidak terduga saat membuka form edit: " + e.getMessage());
        }
    }

    private String getUsernameFromDatabase(int userId) {
        if (userId == -1) return "Guest";
        String username = "User";
        String query = "SELECT username FROM users WHERE id = ?";
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    username = rs.getString("username");
                }
            }
        } catch (SQLException e) {
            AppLog.error("Gagal membaca nama pengguna", e);
        }
        return username;
    }

    private void loadScene(String fxmlPath) {
        if (btnHome == null || btnHome.getScene() == null) {
            showAlert(Alert.AlertType.ERROR, "Kesalahan Navigasi", "Tidak dapat melakukan navigasi.");
            return;
        }
        try {
            URL fxmlUrl = getClass().getResource(fxmlPath);
            if (fxmlUrl == null) {
                AppLog.warn("Tampilan tidak ditemukan: " + fxmlPath);
                showAlert(Alert.AlertType.ERROR, "Kesalahan Navigasi", "File tampilan tidak ditemukan: " + fxmlPath);
                return;
            }
            Parent root = FXMLLoader.load(fxmlUrl);
            Stage stage = (Stage) btnHome.getScene().getWindow();
            stage.getScene().setRoot(root);
        } catch (IOException e) {
            AppLog.error("Gagal memuat tampilan " + fxmlPath, e);
            showAlert(Alert.AlertType.ERROR, "Kesalahan Pemuatan", "Gagal memuat tampilan: " + fxmlPath);
        }
    }
    private void startClockThread() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);
    }
    private void showAlert(Alert.AlertType alertType, String title, String message) {
        Alert alert = new Alert(alertType);
        if (ToDoListApplication.getPrimaryStage() != null && ToDoListApplication.getPrimaryStage().isShowing())
            alert.initOwner(ToDoListApplication.getPrimaryStage());
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
    @FXML private void handleSemuaTugasClick(MouseEvent event) {
        try {
            ToDoListApplication.navigateToViewAndPassQuery(
                    "semuatugas.fxml",
                    "Semua Tugas",
                    true,
                    "",
                    SemuaTugasController.class
            );
        } catch (IOException e) {
            AppLog.error("Gagal memuat ulang halaman Semua Tugas", e);
            showAlert(Alert.AlertType.ERROR, "Navigasi Error", "Gagal memuat ulang halaman Semua Tugas.");
        }
    }
    @FXML private void handleHomeClick(MouseEvent event) { loadScene("/com/rplbo/ukdw/todolistfix/todolist.fxml"); }
    @FXML private void handleKategoriClick(MouseEvent event) { loadScene("/com/rplbo/ukdw/todolistfix/kategori.fxml"); }
    @FXML private void handlePrioritasClick(MouseEvent event) { loadScene("/com/rplbo/ukdw/todolistfix/prioritas.fxml"); }

    @FXML
    private void actionTambahTugas(ActionEvent event) {

        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/com/rplbo/ukdw/todolistfix/tambahtugas.fxml")
            );

            Parent root = loader.load();

            Stage stage = (Stage) btnTambahTugas.getScene().getWindow();
            stage.getScene().setRoot(root);
            stage.setTitle("Tambah Tugas Baru");

        } catch (IOException e) {
            AppLog.error("Gagal membuka form tambah tugas", e);
            showAlert(
                    Alert.AlertType.ERROR,
                    "Kesalahan Pemuatan FXML",
                    "Gagal memuat halaman tambah tugas: " + e.getMessage()
            );
        }
    }

    @FXML private void handleAgentClick(javafx.scene.input.MouseEvent event) { ShellSupport.agent(); }

    @FXML private void handleLogClick(javafx.scene.input.MouseEvent event) { ShellSupport.activity(); }
}
