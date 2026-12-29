package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.agent.AgentEvent;
import com.rplbo.ukdw.todolistfix.agent.AgentOrchestrator;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.RiskLevel;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextArea;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Layar Agent Workspace: tempel brief klien, jalankan agen, lihat jejaknya secara live. */
public class AgentController {

    private static final String EXAMPLE_BRIEF = """
            [WA] Mbak Rina (Kopi Senja): Halo kak! Mau bikin logo baru + 5 desain feed IG buat launching Kopi Senja ya.
            [WA] Mbak Rina (Kopi Senja): Budget kami 2 juta, butuh sebelum tanggal %s karena mau grand opening.
            [WA] Mbak Rina (Kopi Senja): Revisi 2x cukup kan kak? Nanti tolong kirim penawarannya juga ya, makasih!""";

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private TextArea txtBrief;
    @FXML private Button btnRun;
    @FXML private Button btnExample;
    @FXML private ListView<AgentEvent> traceList;
    @FXML private Label lblRunStatus;
    @FXML private ProgressIndicator spinner;
    @FXML private Label lblStats;
    @FXML private Button btnReview;
    @FXML private Button btnStop;
    @FXML private Label lblRunHint;
    @FXML private Button btnAiSettings;
    @FXML private HBox aiNotice;
    @FXML private Label lblAiNotice;

    /** Langkah yang detail teknisnya sedang dibuka; disimpan di sini karena sel daftar dipakai ulang. */
    private final Set<AgentEvent> openDetails = new HashSet<>();
    private Timeline elapsed;
    private boolean aiActive;

    @FXML
    public void initialize() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);

        txtBrief.setText(AgentSession.brief());
        txtBrief.textProperty().addListener((o, a, b) -> {
            AgentSession.setBrief(b);
            refreshButtons();
        });

        traceList.setItems(AgentSession.trace());
        traceList.setCellFactory(list -> new TraceCell(openDetails));
        traceList.setPlaceholder(placeholder());
        ListChangeListener<AgentEvent> autoScroll = c ->
                traceList.scrollTo(Math.max(0, traceList.getItems().size() - 1));
        javafx.beans.value.ChangeListener<Boolean> runState = (o, was, now) -> {
            if (now) {
                showRunning();
            } else {
                if (elapsed != null) elapsed.stop();
                showResult(AgentSession.lastResult());
            }
            refreshButtons();
        };
        AgentSession.trace().addListener(autoScroll);
        AgentSession.runningProperty().addListener(runState);
        // State agen bersifat global; lepas listener saat layar ini ditutup.
        traceList.sceneProperty().addListener((o, old, scene) -> {
            if (scene == null) {
                AgentSession.trace().removeListener(autoScroll);
                AgentSession.runningProperty().removeListener(runState);
                if (elapsed != null) elapsed.stop();
            }
        });

        if (AgentSession.isRunning()) showRunning(); else showResult(AgentSession.lastResult());
        checkAi();
    }

    private void checkAi() {
        String problem = AgentSession.aiProblem();
        aiActive = problem == null;
        lblAiNotice.setText(ClaudeClientFactory.NOT_SET.equals(problem)
                ? "AI belum aktif. Hubungkan dengan kode akses proxy atau API key Anthropic supaya agen bisa bekerja." : problem);
        aiNotice.setVisible(!aiActive);
        aiNotice.setManaged(!aiActive);
        refreshButtons();
    }

    // ------------------------------------------------------------------ actions

    @FXML
    private void handleAiSettings() {
        AiSettingsController.open(btnAiSettings.getScene().getWindow());
        checkAi();
    }

    @FXML
    private void handleExample() {
        txtBrief.setText(exampleBrief(LocalDate.now()));
        txtBrief.requestFocus();
    }

    /** Deadline klien selalu tiga minggu lagi, supaya contohnya tidak pernah basi. */
    static String exampleBrief(LocalDate today) {
        return EXAMPLE_BRIEF.formatted(DateText.dayAndMonth(today.plusWeeks(3)));
    }

    @FXML
    private void handleRun() {
        String brief = txtBrief.getText() == null ? "" : txtBrief.getText().trim();
        int userId = SessionHelper.getUserId();
        if (brief.isEmpty() || userId == -1 || AgentSession.isRunning() || AgentSession.isExecuting()) return;

        long run = AgentSession.startRun(); // memicu showRunning() lewat listener status
        BooleanSupplier cancelled = AgentSession.cancelled();

        Task<AgentRunResult> task = new Task<>() {
            @Override
            protected AgentRunResult call() {
                try (AgentOrchestrator agent = AgentSession.newOrchestrator()) {
                    return agent.run(brief, userId,
                            event -> Platform.runLater(() -> AgentSession.addTrace(run, event)), cancelled);
                }
            }
        };
        long started = System.currentTimeMillis();
        task.setOnSucceeded(e -> AgentSession.finishRun(run, task.getValue()));
        task.setOnFailed(e -> {
            AppLog.error("Agen tidak bisa dijalankan", task.getException());
            String message = "Agen berhenti karena kesalahan di aplikasi. Coba jalankan lagi." + AppLog.locationHint();
            AgentSession.addTrace(run, AgentEvent.of(AgentEvent.Type.ERROR, null, null, message));
            AgentSession.finishRun(run, new AgentRunResult("-", AgentRunResult.Status.FAILED, "", java.util.List.of(), 0, 0,
                    System.currentTimeMillis() - started, message));
        });
        Thread worker = new Thread(task, "pinnacle-agent");
        worker.setDaemon(true);
        worker.start();
    }

    @FXML
    private void handleStop() {
        AgentSession.cancelRun();
    }

    @FXML
    private void handleReview() {
        ShellSupport.review();
    }

    // ------------------------------------------------------------------ view state

    private void showRunning() {
        long startedAt = AgentSession.runStartedAt();
        spinner.setVisible(true);
        setStatus("Bekerja…", "status-running");
        lblStats.setText("Agen sedang membaca brief dan menyusun rencana. Belum ada data yang diubah.");
        if (elapsed != null) elapsed.stop();
        elapsed = new Timeline(new KeyFrame(Duration.seconds(1), e -> setStatus(
                "Bekerja… " + (System.currentTimeMillis() - startedAt) / 1000 + " dtk", "status-running")));
        elapsed.setCycleCount(Animation.INDEFINITE);
        elapsed.play();
    }

    private void showResult(AgentRunResult r) {
        spinner.setVisible(false);
        if (r == null) {
            setStatus("Siap", "status-idle");
            lblStats.setText("Tempel brief klien di kiri, lalu jalankan agen.");
            return;
        }
        String stats = r.toolCalls() + " langkah · " + String.format(DateText.LOCALE, "%.1f", r.durationMs() / 1000.0) + " dtk";
        switch (r.status()) {
            case COMPLETED -> setStatus(AgentSession.isExecuted() ? "Rencana sudah dijalankan" : "Rencana siap ditinjau", "status-done");
            case PARTIAL -> setStatus("Rencana belum lengkap", "status-warn");
            case FAILED -> setStatus("Gagal", "status-error");
            case CANCELLED -> setStatus("Dihentikan", "status-warn");
        }
        long write = count(r, RiskLevel.WRITE);
        long external = count(r, RiskLevel.EXTERNAL);
        if (r.status() == AgentRunResult.Status.CANCELLED) {
            lblStats.setText("Permintaan yang sudah terkirim ke Claude mungkin tetap dihitung.");
            return;
        }
        if (r.status() == AgentRunResult.Status.FAILED) {
            lblStats.setText("Tidak ada data yang berubah. Perbaiki masalahnya lalu jalankan lagi.");
            return;
        }
        lblStats.setText(r.hasPendingActions()
                ? stats + "  ·  " + write + " ubah data, " + external + " aksi eksternal"
                : stats + (r.error() != null ? "" : "  ·  tidak ada usulan perubahan"));
    }

    private static long count(AgentRunResult r, RiskLevel risk) {
        return r.pendingActions().stream().filter(a -> a.risk() == risk).count();
    }

    private void setStatus(String text, String styleClass) {
        lblRunStatus.setText(text);
        lblRunStatus.getStyleClass().removeIf(s -> s.startsWith("status-"));
        lblRunStatus.getStyleClass().add(styleClass);
    }

    private void refreshButtons() {
        boolean running = AgentSession.isRunning();
        boolean loggedIn = SessionHelper.getUserId() != -1;
        String brief = txtBrief.getText() == null ? "" : txtBrief.getText().trim();
        btnRun.setDisable(running || brief.isEmpty() || !loggedIn || !aiActive);
        btnRun.setText(running ? "Agen bekerja…" : "Jalankan agen");
        btnExample.setDisable(running);
        btnStop.setVisible(running);
        btnStop.setManaged(running);
        btnReview.setVisible(!running);
        btnReview.setManaged(!running);
        txtBrief.setEditable(!running);

        AgentRunResult r = AgentSession.lastResult();
        boolean hasPlan = !running && r != null && r.hasPendingActions();
        btnReview.setDisable(!hasPlan);
        btnReview.setText(hasPlan
                ? (AgentSession.isExecuted() ? "Lihat hasilnya" : "Tinjau rencana (" + r.pendingActions().size() + " aksi)")
                : "Tinjau rencana");
        lblRunHint.setText(loggedIn ? "Brief, proyek, dan tugasmu dikirim ke Claude (Anthropic)."
                : "Masuk dulu untuk menjalankan agen.");
    }

    private static VBox placeholder() {
        Label title = new Label("Belum ada aktivitas agen");
        title.getStyleClass().add("card-title");
        Label text = new Label("Setiap langkah agen akan muncul di sini: rencana, data yang dibaca, "
                + "dan perubahan yang diusulkan. Perubahan baru dijalankan setelah kamu menyetujuinya.");
        text.setWrapText(true);
        text.getStyleClass().add("empty-state");
        text.setMaxWidth(380);
        text.setStyle("-fx-text-alignment: center;");
        VBox box = new VBox(6, AgentUi.iconChip(AgentUi.ICON_EYE, "indigo"), title, text);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    // ------------------------------------------------------------------ trace cell

    private static final class TraceCell extends ListCell<AgentEvent> {
        private final Set<AgentEvent> openDetails;

        TraceCell(Set<AgentEvent> openDetails) {
            this.openDetails = openDetails;
            setPrefWidth(0); // supaya teks panjang dibungkus, bukan memaksa scroll horizontal
            getStyleClass().add("trace-cell");
        }

        @Override
        protected void updateItem(AgentEvent e, boolean empty) {
            super.updateItem(e, empty);
            setText(null);
            if (empty || e == null) {
                setGraphic(null);
                return;
            }
            String tone;
            String icon;
            String title;
            switch (e.type()) {
                case STARTED -> { tone = "sky"; icon = AgentUi.ICON_PLAY; title = "Agen mulai bekerja"; }
                case PLAN -> { tone = "violet"; icon = AgentUi.ICON_LIST; title = "Rencana kerja agen"; }
                case TOOL_RESULT -> { tone = "sky"; icon = AgentUi.ICON_EYE; title = AgentUi.toolLabel(e.toolName()); }
                case HELD -> {
                    tone = e.risk() == RiskLevel.EXTERNAL ? "pink" : "amber";
                    icon = AgentUi.ICON_PAUSE;
                    title = "Diusulkan · " + AgentUi.toolLabel(e.toolName());
                }
                case TOOL_ERROR -> { tone = "rose"; icon = AgentUi.ICON_ALERT; title = "Diperbaiki agen · " + AgentUi.toolLabel(e.toolName()); }
                case MODEL_TEXT -> { tone = "indigo"; icon = AgentUi.ICON_CHAT; title = "Ringkasan agen"; }
                case CANCELLED -> { tone = "amber"; icon = AgentUi.ICON_STOP; title = "Dihentikan"; }
                case DONE -> { tone = "emerald"; icon = AgentUi.ICON_CHECK; title = "Selesai"; }
                default -> { tone = "rose"; icon = AgentUi.ICON_X; title = "Gagal"; }
            }

            Label lblTitle = new Label(title);
            lblTitle.getStyleClass().add("trace-title");
            lblTitle.setWrapText(true);
            lblTitle.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(lblTitle, Priority.ALWAYS);
            Label time = new Label(CLOCK.format(e.at()));
            time.getStyleClass().add("trace-time");
            time.setMinWidth(USE_PREF_SIZE);
            HBox head = new HBox(8, lblTitle);
            head.setAlignment(Pos.CENTER_LEFT);
            Label badge = e.type() == AgentEvent.Type.TOOL_RESULT || e.type() == AgentEvent.Type.HELD
                    ? AgentUi.riskBadge(e.risk()) : null;
            if (badge != null) head.getChildren().add(badge);
            head.getChildren().add(time);

            VBox body = new VBox(3, head);
            String msg = e.message() == null ? "" : e.message().trim();
            if (!msg.isEmpty() && e.type() != AgentEvent.Type.STARTED) {
                Label text = new Label(msg);
                text.setWrapText(true);
                text.getStyleClass().add("trace-text");
                body.getChildren().add(text);
            }
            if (e.detail() != null) addDetail(body, e);
            HBox.setHgrow(body, Priority.ALWAYS);
            body.setMinWidth(0);

            HBox row = new HBox(12, AgentUi.iconChip(icon, tone), body);
            row.setAlignment(Pos.TOP_LEFT);
            row.getStyleClass().addAll("trace-row", "trace-" + tone);
            setGraphic(row);
        }

        private void addDetail(VBox body, AgentEvent e) {
            Label detail = new Label(e.detail());
            detail.setWrapText(true);
            detail.getStyleClass().add("trace-data");
            Hyperlink toggle = new Hyperlink();
            toggle.getStyleClass().add("trace-toggle");
            Runnable refresh = () -> {
                boolean open = openDetails.contains(e);
                detail.setVisible(open);
                detail.setManaged(open);
                toggle.setText(open ? "Sembunyikan detail teknis" : "Lihat detail teknis");
                toggle.setVisited(false);
            };
            toggle.setOnAction(a -> {
                if (!openDetails.remove(e)) openDetails.add(e);
                refresh.run();
            });
            refresh.run();
            body.getChildren().addAll(toggle, detail);
        }
    }

    // ------------------------------------------------------------------ navigation

    @FXML private void handleHomeClick(MouseEvent e) { ShellSupport.home(); }
    @FXML private void handleAgentClick(MouseEvent e) { ShellSupport.agent(); }
    @FXML private void handleSemuaTugasClick(MouseEvent e) { ShellSupport.tasks(); }
    @FXML private void handleKategoriClick(MouseEvent e) { ShellSupport.categories(); }
    @FXML private void handlePrioritasClick(MouseEvent e) { ShellSupport.priorities(); }
    @FXML private void handleLogoutClick(MouseEvent e) { ShellSupport.logout(); }
    @FXML private void handleExitClick(MouseEvent e) { ShellSupport.exit(); }

    @FXML private void handleLogClick(javafx.scene.input.MouseEvent event) { ShellSupport.activity(); }
}
