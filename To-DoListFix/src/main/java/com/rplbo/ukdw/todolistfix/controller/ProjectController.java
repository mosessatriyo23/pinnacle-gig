package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.Icon;
import com.rplbo.ukdw.todolistfix.agent.AgentText;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.dao.TaskDAOManager;
import com.rplbo.ukdw.todolistfix.dao.TaskDao;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.ProjectStatus;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

/** Satu proyek: tugasnya, statusnya sampai lunas, hitungan revisi, dan pesan atau penawaran untuk kliennya. */
public class ProjectController {

    private static final String DONE = "Selesai";
    private static final String OPEN = "Belum Selesai";

    /** Proyek yang dibuka; kepemilikannya diperiksa lagi setiap kali halaman dimuat. */
    private static int openId = -1;

    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblProjectName;
    @FXML private Label lblFee;
    @FXML private VBox paneProject;
    @FXML private VBox paneMissing;
    @FXML private Label lblDescription;
    @FXML private ToggleButton btnRunning;
    @FXML private ToggleButton btnFinished;
    @FXML private ToggleButton btnPaid;
    @FXML private HBox noticeBar;
    @FXML private Label lblNotice;
    @FXML private Button btnNotice;
    @FXML private Label lblProgress;
    @FXML private ProgressBar barProgress;
    @FXML private Label lblProgressSub;
    @FXML private Label lblRevision;
    @FXML private Label lblRevisionSub;
    @FXML private Button btnRevisionLess;
    @FXML private Label lblClient;
    @FXML private Label lblContact;
    @FXML private Label lblTasks;
    @FXML private TableView<Task> tabell;
    @FXML private TableColumn<Task, String> colTitle;
    @FXML private TableColumn<Task, LocalDateTime> colDeadline;
    @FXML private TableColumn<Task, String> colHours;
    @FXML private TableColumn<Task, String> colStatus;
    @FXML private TableColumn<Task, Void> colAction;
    @FXML private TableColumn<Task, Void> colEdit;

    private final KategoriDao projects = new KategoriDAOManager();
    private final TaskDao tasks = new TaskDAOManager();
    private final ToggleGroup status = new ToggleGroup();
    private int userId;
    private Kategori project;
    private Runnable noticeAction;

    public static void open(int projectId) {
        openId = projectId;
        ShellSupport.go("proyek", "Pinnacle - Proyek");
    }

    @FXML
    public void initialize() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);
        userId = SessionHelper.getUserId();
        btnRunning.setUserData(ProjectStatus.BERJALAN);
        btnFinished.setUserData(ProjectStatus.SELESAI);
        btnPaid.setUserData(ProjectStatus.LUNAS);
        status.getToggles().addAll(btnRunning, btnFinished, btnPaid);
        status.getToggles().forEach(t -> ((ToggleButton) t).setOnAction(e -> changeStatus((ProjectStatus) t.getUserData())));
        configureTable();
        showNotice(null, null, null);
        reload();
    }

    // ------------------------------------------------------------------ tampilan

    private void reload() {
        List<Task> all = List.of();
        try {
            project = projects.findKategori(openId, userId);
            if (project != null) all = tasks.getTasksByKategoriIdAndUserId(openId, userId);
        } catch (SQLException e) {
            AppLog.error("Gagal memuat proyek", e);
            DialogUtil.showFailure("Proyek tidak bisa dimuat");
            project = null;
        }
        boolean found = project != null;
        paneProject.setVisible(found);
        paneProject.setManaged(found);
        paneMissing.setVisible(!found);
        paneMissing.setManaged(!found);
        if (!found) {
            lblProjectName.setText("Proyek");
            lblFee.setText("Tidak ada proyek yang dibuka");
            return;
        }
        ProjectStatus now = project.getStatus();
        long unfinished = all.stream().filter(t -> !DONE.equals(t.getProgress())).count();

        withTooltip(lblProjectName, project.getNamaKategori());
        lblFee.setText(project.getFee() == null ? "Fee belum diisi"
                : "Fee " + PinnacleTools.rupiah(project.getFee()) + (now == ProjectStatus.LUNAS ? ", sudah dibayar" : ", belum dibayar"));
        String description = project.getDeskripsi() == null ? "" : project.getDeskripsi().trim();
        withTooltip(lblDescription, description);
        lblDescription.setVisible(!description.isEmpty());
        lblDescription.setManaged(!description.isEmpty());
        for (Toggle toggle : status.getToggles()) {
            ToggleButton button = (ToggleButton) toggle;
            ProjectStatus target = (ProjectStatus) button.getUserData();
            button.setVisible(target == now || now.canBecome(target));
            button.setManaged(button.isVisible());
            if (target == now) status.selectToggle(button);
        }
        boolean locked = now == ProjectStatus.LUNAS;
        btnPaid.setGraphic(locked ? new Icon(AgentUi.ICON_LOCK, 14, "btn-glyph") : null);
        btnPaid.setTooltip(locked ? new Tooltip("Proyek sudah lunas, jadi statusnya terkunci.") : null);

        showProgress(all, unfinished, now);
        showRevisions();
        lblClient.setText(project.getClientName() == null || project.getClientName().isBlank() ? "Nama klien belum diisi" : project.getClientName());
        lblClient.setTooltip(new Tooltip(lblClient.getText()));
        List<String> contact = Stream.of(project.getClientEmail(), project.getClientWhatsapp()).filter(Objects::nonNull).toList();
        withTooltip(lblContact, contact.isEmpty() ? "Email dan WhatsApp belum diisi" : String.join(" · ", contact));

        lblTasks.setText("Tugas (" + all.size() + ")");
        tabell.getItems().setAll(all);
    }

    private void showProgress(List<Task> all, long unfinished, ProjectStatus now) {
        long finished = all.size() - unfinished;
        lblProgress.setText(all.isEmpty() ? "Belum ada tugas" : finished + " dari " + all.size() + " selesai");
        barProgress.setProgress(all.isEmpty() ? 0 : (double) finished / all.size());
        String sub;
        if (all.isEmpty()) {
            sub = "Tambah tugas untuk mulai menghitung kemajuannya.";
        } else if (unfinished == 0) {
            sub = now == ProjectStatus.BERJALAN ? "Semua tugas selesai. Ubah status bila proyeknya sudah diserahkan." : "Semua tugas selesai.";
        } else {
            double hours = all.stream().filter(t -> !DONE.equals(t.getProgress()) && t.getEstimasiJam() != null).mapToDouble(Task::getEstimasiJam).sum();
            // Tugas yang belum selesai urut dari deadline terdekat.
            LocalDateTime next = all.get(0).getDeadline();
            sub = (hours > 0 ? "Sisa " + hours(hours) + " jam" : "Belum ada estimasi jam")
                    + (next == null ? "" : ", deadline terdekat " + DateText.date(next.toLocalDate()));
        }
        lblProgressSub.setText(sub);
    }

    private void showRevisions() {
        int used = project.getRevisiTerpakai();
        Integer quota = project.getRevisiKuota();
        lblRevision.setText(quota == null ? used + " dicatat" : used + " dari " + quota + " terpakai");
        lblRevisionSub.setText(quota == null ? "Isi kuota revisi lewat Edit proyek supaya sisanya terhitung."
                : used < quota ? "Sisa " + (quota - used) + " revisi."
                : used == quota ? "Kuota habis. Revisi berikutnya di luar kesepakatan."
                : (used - quota) + " revisi di luar kuota.");
        lblRevision.getStyleClass().remove("value-alert");
        if (quota != null && used >= quota) lblRevision.getStyleClass().add("value-alert");
        btnRevisionLess.setDisable(used == 0);
    }

    /** @param action teks tombolnya, atau null bila cukup pemberitahuan */
    private void showNotice(String text, String action, Runnable onAction) {
        noticeBar.setVisible(text != null);
        noticeBar.setManaged(text != null);
        lblNotice.setText(text == null ? "" : text);
        btnNotice.setVisible(action != null);
        btnNotice.setManaged(action != null);
        if (action != null) btnNotice.setText(action);
        noticeAction = onAction;
    }

    @FXML
    private void handleNotice() { noticeAction.run(); }

    private void configureTable() {
        TaskCells.text(colTitle, TaskCells::title, TaskCells::titleAndDescription);
        TaskCells.deadline(colDeadline);
        TaskCells.text(colHours, t -> t.getEstimasiJam() == null ? "-" : hours(t.getEstimasiJam()) + " jam", t -> null);
        badge(colStatus, t -> DONE.equals(t.getProgress()) ? DONE : t.isPrioritas() ? "Prioritas" : "Belum selesai",
                text -> DONE.equals(text) ? "badge-emerald" : "Prioritas".equals(text) ? "badge-amber" : "badge-slate");
        colAction.setCellFactory(col -> new TableCell<>() {
            private final Button finish = button("Selesai", AgentUi.ICON_CHECK);
            private final Button restore = button("Kembalikan", AgentUi.ICON_UNDO);

            private Button button(String text, String icon) {
                Button b = new Button(text, new Icon(icon, 14, "btn-glyph"));
                b.setMnemonicParsing(false);
                b.setMinWidth(Region.USE_PREF_SIZE);
                b.getStyleClass().add("btn-sm");
                b.setOnAction(e -> toggleDone(getTableRow().getItem()));
                return b;
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                Task task = empty || getTableRow() == null ? null : getTableRow().getItem();
                setGraphic(task == null ? null : DONE.equals(task.getProgress()) ? restore : finish);
            }
        });
        colEdit.setCellFactory(col -> new TableCell<>() {
            private final Button edit = editButton();

            {
                edit.setOnAction(e -> {
                    EditTugasController.open(getTableRow().getItem(), userId, window());
                    reload();
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : edit);
            }
        });
    }

    /** Sel berisi satu lencana berwarna. */
    static <T> void badge(TableColumn<T, String> column, java.util.function.Function<T, String> value, java.util.function.Function<String, String> style) {
        column.setCellValueFactory(cd -> new javafx.beans.property.ReadOnlyObjectWrapper<>(value.apply(cd.getValue())));
        column.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(String text, boolean empty) {
                super.updateItem(text, empty);
                setGraphic(empty || text == null ? null : badge);
                if (empty || text == null) return;
                badge.setText(text);
                badge.getStyleClass().setAll("label", "badge", style.apply(text));
            }
        });
    }

    static String badgeStyle(String statusLabel) {
        return switch (ProjectStatus.of(statusLabel)) {
            case BERJALAN -> "badge-sky";
            case SELESAI -> "badge-amber";
            case LUNAS -> "badge-emerald";
        };
    }

    private static Button editButton() {
        Icon glyph = new Icon(AgentUi.ICON_EDIT, 16, "btn-glyph");
        Button b = new Button();
        b.setGraphic(glyph);
        b.getStyleClass().add("btn-icon");
        b.setTooltip(new Tooltip("Edit tugas"));
        b.setAccessibleText("Edit tugas");
        return b;
    }

    private static void withTooltip(Label label, String text) {
        label.setText(text);
        label.setTooltip(text.isEmpty() ? null : new Tooltip(text));
    }

    private static String hours(double hours) {
        return String.format(DateText.LOCALE, hours == Math.rint(hours) ? "%.0f" : "%.1f", hours);
    }

    private Window window() { return paneProject.getScene().getWindow(); }

    // ------------------------------------------------------------------ aksi

    private interface Change { boolean run() throws SQLException; }

    /** Menyimpan satu perubahan lalu memuat ulang halaman, juga bila gagal, supaya yang tampil selalu isi database. */
    private boolean save(String failure, Change change) {
        boolean saved = false;
        try {
            saved = change.run();
            if (!saved) DialogUtil.showError(failure, "Datanya mungkin sudah dihapus.");
        } catch (SQLException e) {
            AppLog.error(failure, e);
            DialogUtil.showFailure(failure);
        }
        reload();
        return saved;
    }

    private void changeStatus(ProjectStatus next) {
        ProjectStatus before = project.getStatus();
        long unfinished = tabell.getItems().stream().filter(t -> !DONE.equals(t.getProgress())).count();
        if (next == before || before == ProjectStatus.BERJALAN && unfinished > 0 && !DialogUtil.showConfirm("Tandai proyek " + next.label().toLowerCase(Locale.ROOT) + "?",
                unfinished + " tugas belum selesai. Tugasnya tetap ada di sini dan di Semua Tugas.", "Tandai " + next.label().toLowerCase(Locale.ROOT))) {
            reload(); // tombol yang diklik kembali ke status semula
            return;
        }
        // Lunas mengunci status, jadi ditanyakan dulu dan tidak punya "Urungkan".
        if (next == ProjectStatus.LUNAS && !DialogUtil.showDanger("Tandai proyek lunas?",
                "Setelah lunas, statusnya terkunci dan tidak bisa kembali ke Selesai atau Berjalan.", "Tandai lunas")) {
            reload();
            return;
        }
        if (!save("Status tidak tersimpan", () -> projects.updateStatus(project.getId(), userId, next))) return;
        if (next == ProjectStatus.LUNAS) {
            showNotice("Proyek sudah lunas. Statusnya terkunci.", null, null);
            return;
        }
        showNotice("Status proyek menjadi " + next.label() + ".", "Urungkan", () -> {
            showNotice(null, null, null);
            save("Status tidak tersimpan", () -> projects.updateStatus(project.getId(), userId, before));
        });
    }

    private void toggleDone(Task task) {
        boolean finished = DONE.equals(task.getProgress());
        if (!save("Tugas tidak tersimpan", () -> tasks.updateTaskProgress(task.getId(), finished ? OPEN : DONE, userId))) return;
        if (finished) {
            showNotice(null, null, null);
        } else {
            showNotice("\"" + task.getJudul() + "\" ditandai selesai.", "Urungkan", () -> {
                showNotice(null, null, null);
                save("Tugas tidak tersimpan", () -> tasks.updateTaskProgress(task.getId(), task.getProgress() == null ? OPEN : task.getProgress(), userId));
            });
        }
    }

    @FXML
    private void handleAddTask() { TambahTugasController.open(project.getId()); }

    @FXML
    private void handleRevision() {
        int used = project.getRevisiTerpakai();
        Integer quota = project.getRevisiKuota();
        if (quota != null && used >= quota && !DialogUtil.showConfirm("Kuota revisi sudah habis",
                "Kesepakatannya " + quota + " revisi dan semuanya sudah terpakai. Bicarakan biaya tambahan dengan klien sebelum mengerjakannya.",
                "Tetap catat")) return;
        saveRevisions(used + 1);
    }

    @FXML
    private void handleRevisionLess() { saveRevisions(project.getRevisiTerpakai() - 1); }

    private void saveRevisions(int count) {
        save("Revisi tidak tersimpan", () -> projects.updateRevisiTerpakai(project.getId(), userId, count));
    }

    @FXML
    private void handleContact() {
        if (ClientDialogs.contact(window(), userId, project)) reload();
    }

    @FXML
    private void handleMessage() {
        PendingAction sent = ClientDialogs.message(window(), userId, project);
        // Kontak yang baru diisi tersimpan walaupun emailnya gagal atau pesannya hanya dibuka di WhatsApp.
        reload();
        showResult(sent);
    }

    @FXML
    private void handleQuotation() {
        try {
            showResult(ClientDialogs.quotation(window(), userId, project));
        } catch (SQLException e) {
            AppLog.error("Gagal membaca profil penawaran", e);
            DialogUtil.showFailure("Penawaran tidak bisa dibuat");
        }
    }

    private void showResult(PendingAction action) {
        if (action == null) return;
        String result = action.result();
        boolean file = OutputFiles.find(result) != null;
        String text = action.input().get("to_email") != null ? "Email terkirim ke " + action.input().get("to_email") + "."
                : file ? result.substring(0, result.indexOf(": ")) + "." : AgentText.readable(result);
        showNotice(text, file ? "Buka file" : null, () -> OutputFiles.open(result));
    }

    @FXML
    private void handleEdit() { FormKategoriController.open(window(), project, this::reload); }

    // ------------------------------------------------------------------ navigasi

    @FXML private void handleBack() { ShellSupport.categories(); }
    @FXML private void handleHomeClick(MouseEvent e) { ShellSupport.home(); }
    @FXML private void handleAgentClick(MouseEvent e) { ShellSupport.agent(); }
    @FXML private void handleLogClick(MouseEvent e) { ShellSupport.activity(); }
    @FXML private void handleSemuaTugasClick(MouseEvent e) { ShellSupport.tasks(); }
    @FXML private void handleKategoriClick(MouseEvent e) { ShellSupport.categories(); }
    @FXML private void handlePrioritasClick(MouseEvent e) { ShellSupport.priorities(); }
    @FXML private void handleLogoutClick(MouseEvent e) { ShellSupport.logout(); }
    @FXML private void handleExitClick(MouseEvent e) { ShellSupport.exit(); }
}
