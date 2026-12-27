package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.PlanValidationException;
import com.rplbo.ukdw.todolistfix.agent.RiskLevel;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.PinService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.beans.value.ChangeListener;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Control;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Layar Review Plan: semua usulan agen tampil sebagai diff. Pengguna menyetujui, mengedit,
 * atau menolak tiap aksi. Aksi EXTERNAL butuh PIN. Tidak ada yang berubah sebelum tombol Jalankan.
 */
public class ReviewPlanController {

    private static final int MAX_PIN_ATTEMPTS = 3;

    private static final ButtonType CANCEL = new ButtonType("Batal", ButtonBar.ButtonData.CANCEL_CLOSE);

    @FXML private Label lblname;
    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblCountTotal;
    @FXML private Label lblCountWrite;
    @FXML private Label lblCountExternal;
    @FXML private Label lblAgentSummary;
    @FXML private VBox actionList;
    @FXML private VBox problemBox;
    @FXML private Label lblProblems;
    @FXML private VBox resultBox;
    @FXML private Label lblResultTitle;
    @FXML private Label lblResultText;
    @FXML private Label lblSelection;
    @FXML private Button btnSelectAll;
    @FXML private Button btnSelectNone;
    @FXML private Button btnExecute;
    @FXML private Button btnUndo;
    @FXML private Button btnDone;

    private AgentRunResult run;
    private List<PendingAction> actions = List.of();
    private int pinAttempts;
    private boolean undone;

    @FXML
    public void initialize() {
        ShellSupport.init(lblname, lblJmMntDtk, lblTglBlnThn);
        run = AgentSession.lastResult();
        if (run == null || !run.hasPendingActions()) {
            showEmpty();
            return;
        }
        actions = run.pendingActions();
        if (!AgentSession.isExecuted()) {
            // Default: semua usulan dicentang; pengguna tinggal menghapus centang yang tidak diinginkan.
            actions.stream().filter(a -> a.status() == PendingAction.Status.PROPOSED).forEach(PendingAction::approve);
        }
        lblCountTotal.setText(actions.size() + " usulan aksi");
        lblCountWrite.setText(count(RiskLevel.WRITE) + " ubah data");
        lblCountExternal.setText(count(RiskLevel.EXTERNAL) + " aksi eksternal");
        lblAgentSummary.setText(run.finalText() == null || run.finalText().isBlank()
                ? "Agen tidak menulis ringkasan. Periksa setiap usulan di bawah."
                : run.finalText());
        ChangeListener<Boolean> executionState = (o, was, now) -> refresh();
        AgentSession.executingProperty().addListener(executionState);
        // State agen bersifat global; lepas listener saat layar ini ditutup.
        actionList.sceneProperty().addListener((o, old, scene) -> {
            if (scene == null) AgentSession.executingProperty().removeListener(executionState);
        });
        refresh();
    }

    /** Sesuaikan layar dengan keadaan rencana: sedang dijalankan (terkunci), sudah dijalankan, atau masih ditinjau. */
    private void refresh() {
        boolean executing = AgentSession.isExecuting();
        actionList.setDisable(executing);
        btnSelectAll.setDisable(executing);
        btnSelectNone.setDisable(executing);
        if (executing) {
            btnExecute.setDisable(true);
            btnExecute.setText("Menjalankan…");
            return;
        }
        revalidate();
        if (AgentSession.isExecuted()) showExecutedState();
    }

    private long count(RiskLevel risk) {
        return actions.stream().filter(a -> a.risk() == risk).count();
    }

    // ------------------------------------------------------------------ rendering

    private void render() {
        actionList.getChildren().clear();
        for (PendingAction a : actions) actionList.getChildren().add(card(a));
        long approved = approvedCount();
        lblSelection.setText(approved + " dari " + actions.size() + " aksi disetujui");
    }

    private Node card(PendingAction a) {
        String kind = AgentUi.diffKind(a.tool().name());
        String tone = switch (kind) { case "shift" -> "amber"; case "external" -> "pink"; default -> "emerald"; };
        boolean locked = AgentSession.isExecuted();

        CheckBox approve = new CheckBox();
        approve.setSelected(a.status() == PendingAction.Status.APPROVED || a.status() == PendingAction.Status.EXECUTED);
        approve.setDisable(locked);
        approve.setTooltip(new Tooltip("Setujui aksi ini"));
        approve.setAccessibleText("Setujui aksi #" + a.seq());
        approve.selectedProperty().addListener((o, was, now) -> {
            if (now) a.approve(); else a.reject();
            revalidate();
        });

        Label title = new Label("#" + a.seq() + "  " + AgentUi.toolLabel(a.tool().name()));
        title.getStyleClass().add("action-title");
        Label tag = new Label(switch (kind) { case "shift" -> "DIGESER"; case "external" -> "EKSTERNAL"; default -> "BARU"; });
        tag.getStyleClass().addAll("badge", "badge-diff-" + kind);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox head = new HBox(8, title, tag, AgentUi.riskBadge(a.risk()), spacer);
        head.setAlignment(Pos.CENTER_LEFT);

        Label summary = new Label(a.summary());
        summary.setWrapText(true);
        summary.getStyleClass().add("action-summary");
        summary.setMinHeight(Control.USE_PREF_SIZE);
        VBox body = new VBox(4, head, summary);
        Object reason = a.input().get("reason");
        if (reason != null && !reason.toString().isBlank()) {
            Label why = new Label("Alasan: " + reason);
            why.setWrapText(true);
            why.getStyleClass().add("action-meta");
            body.getChildren().add(why);
        }
        if (a.risk() == RiskLevel.EXTERNAL) body.getChildren().add(documentPreview(a.input()));
        if (a.status() == PendingAction.Status.EXECUTED || a.status() == PendingAction.Status.FAILED
                || (locked && a.status() == PendingAction.Status.REJECTED)) {
            body.getChildren().add(resultLine(a));
        }
        HBox.setHgrow(body, Priority.ALWAYS);
        body.setMinWidth(0);

        HBox row = new HBox(14, approve, AgentUi.iconChip(AgentUi.toolIcon(a.tool().name()), tone), body);
        row.setAlignment(Pos.TOP_LEFT);
        row.getStyleClass().addAll("action-card", "diff-" + kind);
        if (a.status() == PendingAction.Status.REJECTED) row.getStyleClass().add("action-rejected");

        if (!locked) {
            Button edit = new Button();
            SVGPath glyph = new SVGPath();
            glyph.setContent(AgentUi.ICON_EDIT);
            glyph.getStyleClass().add("btn-glyph");
            glyph.setScaleX(0.7);
            glyph.setScaleY(0.7);
            edit.setGraphic(glyph);
            edit.getStyleClass().add("btn-icon");
            edit.setTooltip(new Tooltip("Edit usulan"));
            edit.setAccessibleText("Edit aksi #" + a.seq());
            edit.setOnAction(e -> editAction(a));
            row.getChildren().add(edit);
        }
        return row;
    }

    /** Seluruh isi dokumen untuk klien, supaya pengguna tahu persis apa yang disetujui dengan PIN. */
    private static Node documentPreview(Map<String, Object> input) {
        VBox box = new VBox(6);
        box.getStyleClass().add("doc-preview");
        double total = 0;
        if (input.get("items") instanceof List<?> items) {
            for (Object o : items) {
                if (!(o instanceof Map<?, ?> item)) continue;
                double amount = item.get("amount") instanceof Number n ? n.doubleValue() : 0;
                total += amount;
                box.getChildren().add(priceLine(String.valueOf(item.get("description")), amount, "doc-text"));
            }
            box.getChildren().add(priceLine("Total", total, "doc-total"));
        }
        if (input.get("valid_until") != null) box.getChildren().add(docText("Berlaku sampai: " + input.get("valid_until")));
        if (input.get("notes") != null) box.getChildren().add(docText("Catatan: " + input.get("notes")));
        if (input.get("body") != null) box.getChildren().add(docText(String.valueOf(input.get("body"))));
        return box;
    }

    private static Node priceLine(String description, double amount, String styleClass) {
        Label name = new Label(description);
        name.setWrapText(true);
        name.setMinHeight(Control.USE_PREF_SIZE);
        name.setMaxWidth(Double.MAX_VALUE);
        name.getStyleClass().add(styleClass);
        HBox.setHgrow(name, Priority.ALWAYS);
        Label price = new Label(PinnacleTools.rupiah(amount));
        price.setMinWidth(Control.USE_PREF_SIZE);
        price.getStyleClass().add(styleClass);
        return new HBox(12, name, price);
    }

    private static Label docText(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(Control.USE_PREF_SIZE);
        label.getStyleClass().add("doc-text");
        return label;
    }

    private Node resultLine(PendingAction a) {
        String text;
        String badgeClass;
        String badgeText;
        switch (a.status()) {
            case EXECUTED -> {
                badgeText = undone && a.risk() == RiskLevel.WRITE ? "DIBATALKAN" : "DIJALANKAN";
                badgeClass = undone && a.risk() == RiskLevel.WRITE ? "badge-slate" : "badge-emerald";
                text = a.result();
            }
            case FAILED -> { badgeText = "GAGAL"; badgeClass = "badge-rose"; text = a.result(); }
            default -> { badgeText = "DITOLAK"; badgeClass = "badge-slate"; text = "Tidak dijalankan sesuai keputusanmu."; }
        }
        Label badge = new Label(badgeText);
        badge.getStyleClass().addAll("badge", badgeClass);
        badge.setMinWidth(Label.USE_PREF_SIZE);
        Label detail = new Label(text == null ? "" : text);
        detail.setWrapText(true);
        detail.getStyleClass().add("action-meta");
        HBox line = new HBox(8, badge, detail);
        line.setAlignment(Pos.CENTER_LEFT);
        line.setPadding(new Insets(4, 0, 0, 0));
        return line;
    }

    // ------------------------------------------------------------------ validation

    private long approvedCount() {
        return actions.stream().filter(a -> a.status() == PendingAction.Status.APPROVED).count();
    }

    /** Validasi ulang usulan yang dicentang (urutan penting: task bisa bergantung pada proyek di atasnya). */
    private void revalidate() {
        List<String> problems = List.of();
        if (!AgentSession.isExecuted()) {
            try {
                problems = AgentSession.executor().validate(actions, SessionHelper.getUserId());
            } catch (Exception e) {
                AppLog.error("Gagal memeriksa rencana", e);
                problems = List.of("Rencana tidak bisa diperiksa. Buka ulang halaman ini untuk mencoba lagi.");
            }
        }
        render();
        boolean hasProblems = !problems.isEmpty();
        problemBox.setVisible(hasProblems);
        problemBox.setManaged(hasProblems);
        lblProblems.setText(String.join("\n", problems));
        if (!AgentSession.isExecuted()) {
            btnExecute.setDisable(hasProblems || approvedCount() == 0);
            boolean needsPin = actions.stream().anyMatch(a -> a.status() == PendingAction.Status.APPROVED && a.risk().needsPin());
            btnExecute.setText(approvedCount() == 0 ? "Pilih minimal satu aksi"
                    : "Jalankan " + approvedCount() + " aksi" + (needsPin ? " (PIN)" : ""));
        }
    }

    // ------------------------------------------------------------------ actions

    @FXML
    private void handleSelectAll() {
        actions.forEach(PendingAction::approve);
        revalidate();
    }

    @FXML
    private void handleSelectNone() {
        actions.forEach(PendingAction::reject);
        revalidate();
    }

    @FXML
    private void handleExecute() {
        int userId = SessionHelper.getUserId();
        long approved = approvedCount();
        if (approved == 0 || userId == -1) return;

        boolean needsPin = actions.stream().anyMatch(a -> a.status() == PendingAction.Status.APPROVED && a.risk().needsPin());
        boolean pinVerified = false;
        if (needsPin) {
            pinVerified = askPin(userId);
            if (!pinVerified) return;
        } else if (!DialogUtil.showConfirm("Jalankan " + approved + " aksi?",
                "Perubahan akan disimpan ke database dalam satu transaksi. Kamu masih bisa membatalkannya setelah itu.", "Jalankan")) {
            return;
        }

        execute(userId, pinVerified);
    }

    /** Menjalankan rencana di background thread; layar terkunci lewat {@link #refresh()} sampai selesai. */
    void execute(int userId, boolean pinVerified) {
        PlanExecutor executor = AgentSession.executor();
        String runId = run.runId();
        List<PendingAction> plan = actions;
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                return executor.execute(runId, plan, userId, pinVerified);
            }
        };
        long execution = AgentSession.startExecution();
        task.setOnSucceeded(e -> AgentSession.finishExecution(execution, true));
        task.setOnFailed(e -> {
            boolean validation = task.getException() instanceof PlanValidationException;
            if (!validation) AppLog.error("Gagal menjalankan rencana", task.getException());
            // Tidak ada yang dijalankan; masalah validasi tampil lagi di layar lewat refresh().
            if (AgentSession.finishExecution(execution, false) && !validation) {
                DialogUtil.showError("Rencana tidak dijalankan", AgentUi.problemText(task.getException()));
            }
        });
        Thread worker = new Thread(task, "pinnacle-plan");
        worker.setDaemon(true);
        worker.start();
    }

    private void showExecutedState() {
        long executed = actions.stream().filter(a -> a.status() == PendingAction.Status.EXECUTED).count();
        long failed = actions.stream().filter(a -> a.status() == PendingAction.Status.FAILED).count();
        long rejected = actions.stream().filter(a -> a.status() == PendingAction.Status.REJECTED).count();
        boolean success = failed == 0;

        resultBox.setVisible(true);
        resultBox.setManaged(true);
        resultBox.getStyleClass().removeAll("result-ok", "result-fail");
        resultBox.getStyleClass().add(success ? "result-ok" : "result-fail");
        boolean dataSaved = actions.stream().anyMatch(a ->
                a.status() == PendingAction.Status.EXECUTED && a.risk() == RiskLevel.WRITE);
        lblResultTitle.setText(undone ? "Perubahan sudah dibatalkan"
                : success ? "Rencana berhasil dijalankan"
                : dataSaved ? "Perubahan tersimpan, tapi dokumen gagal dibuat"
                : executed == 0 ? "Rencana gagal dijalankan" : "Sebagian rencana gagal");
        lblResultText.setText(executed + " dijalankan · " + failed + " gagal · " + rejected + " ditolak. "
                + (undone ? "Data dikembalikan seperti sebelum agen dijalankan."
                : success ? "Semua keputusan tercatat di log aktivitas agen."
                : (dataSaved ? "" : "Tidak ada data yang berubah. ") + "Penyebabnya tertulis di aksi yang gagal."));

        problemBox.setVisible(false);
        problemBox.setManaged(false);
        btnExecute.setVisible(false);
        btnExecute.setManaged(false);
        btnSelectAll.setDisable(true);
        btnSelectNone.setDisable(true);
        boolean canUndo = !undone && actions.stream().anyMatch(a ->
                a.status() == PendingAction.Status.EXECUTED && a.risk() == RiskLevel.WRITE && a.tool().undoable());
        btnUndo.setVisible(canUndo);
        btnUndo.setManaged(canUndo);
        btnDone.setVisible(true);
        btnDone.setManaged(true);
        lblSelection.setText(executed + " aksi dijalankan");
        render();
        lblSelection.setText(executed + " aksi dijalankan");
    }

    @FXML
    private void handleUndo() {
        if (!DialogUtil.showConfirm("Batalkan perubahan?",
                "Semua perubahan database dari rencana ini dikembalikan. File penawaran atau draf email yang sudah dibuat tidak ikut terhapus.", "Batalkan perubahan")) {
            return;
        }
        try {
            int count = AgentSession.executor().undoRun(run.runId(), SessionHelper.getUserId());
            undone = true;
            showExecutedState();
            DialogUtil.showSuccess("Perubahan dibatalkan", count + " aksi berhasil dibatalkan.");
        } catch (Exception e) {
            AppLog.error("Undo gagal", e);
            DialogUtil.showError("Tidak bisa dibatalkan", AgentUi.problemText(e));
        }
    }

    @FXML
    private void handleDone() {
        ShellSupport.home();
    }

    @FXML
    private void handleBack() {
        ShellSupport.agent();
    }

    private void showEmpty() {
        lblCountTotal.setText("0 usulan aksi");
        lblCountWrite.setText("0 ubah data");
        lblCountExternal.setText("0 aksi eksternal");
        lblAgentSummary.setText("Belum ada rencana untuk ditinjau. Jalankan agen dari halaman Agen AI terlebih dahulu.");
        Label empty = new Label("Belum ada usulan dari agen.");
        empty.getStyleClass().add("empty-state");
        actionList.getChildren().setAll(empty);
        problemBox.setVisible(false);
        problemBox.setManaged(false);
        btnExecute.setDisable(true);
        btnSelectAll.setDisable(true);
        btnSelectNone.setDisable(true);
        lblSelection.setText("");
    }

    // ------------------------------------------------------------------ dialogs

    private Dialog<ButtonType> dialog(String title, String subtitle) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(actionList.getScene().getWindow());
        d.setTitle(title);
        DialogPane pane = d.getDialogPane();
        pane.getStylesheets().add(getClass().getResource("/com/rplbo/ukdw/css/styles.css").toExternalForm());
        pane.getStyleClass().add("pin-dialog");
        Label head = new Label(title);
        head.getStyleClass().add("card-title");
        Label sub = new Label(subtitle);
        sub.setWrapText(true);
        sub.getStyleClass().add("field-hint");
        VBox header = new VBox(3, head, sub);
        header.setPadding(new Insets(18, 20, 4, 20));
        pane.setHeader(header);
        return d;
    }

    /** Minta PIN (atau buat PIN baru bila belum ada). @return true bila terverifikasi. */
    private boolean askPin(int userId) {
        try {
            if (!PinService.hasPin(userId)) return createPin(userId);
        } catch (Exception e) {
            AppLog.error("Gagal membaca PIN", e);
            DialogUtil.showFailure("PIN tidak bisa diperiksa");
            return false;
        }
        if (pinAttempts >= MAX_PIN_ATTEMPTS) {
            DialogUtil.showError("PIN terkunci", "PIN salah " + MAX_PIN_ATTEMPTS + " kali. Buka ulang halaman ini untuk mencoba lagi.");
            return false;
        }
        Dialog<ButtonType> d = dialog("Masukkan PIN",
                "Rencana ini berisi aksi eksternal (dokumen untuk klien). Masukkan PIN " + PinService.LENGTH + " digit untuk menyetujuinya.");
        PasswordField pin = new PasswordField();
        pin.setPromptText("PIN " + PinService.LENGTH + " digit");
        pin.setAccessibleText("PIN " + PinService.LENGTH + " digit");
        VBox content = new VBox(8, pin);
        content.setPadding(new Insets(6, 20, 6, 20));
        d.getDialogPane().setContent(content);
        ButtonType ok = new ButtonType("Setujui & jalankan", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(CANCEL, ok);
        pin.requestFocus();
        Optional<ButtonType> r = d.showAndWait();
        if (r.isEmpty() || r.get() != ok) return false;
        try {
            if (PinService.verify(userId, pin.getText())) {
                pinAttempts = 0;
                return true;
            }
        } catch (Exception e) {
            AppLog.error("Gagal memeriksa PIN", e);
            DialogUtil.showFailure("PIN tidak bisa diperiksa");
            return false;
        }
        pinAttempts++;
        DialogUtil.showError("PIN salah", "Sisa percobaan: " + Math.max(0, MAX_PIN_ATTEMPTS - pinAttempts));
        return false;
    }

    private boolean createPin(int userId) {
        Dialog<ButtonType> d = dialog("Buat PIN persetujuan",
                "PIN dipakai setiap kali agen ingin membuat dokumen untuk klien. Buat " + PinService.LENGTH + " digit angka.");
        PasswordField pin = new PasswordField();
        pin.setPromptText("PIN baru");
        pin.setAccessibleText("PIN baru, " + PinService.LENGTH + " digit");
        PasswordField confirm = new PasswordField();
        confirm.setPromptText("Ulangi PIN");
        confirm.setAccessibleText("Ulangi PIN");
        VBox content = new VBox(8, pin, confirm);
        content.setPadding(new Insets(6, 20, 6, 20));
        d.getDialogPane().setContent(content);
        ButtonType ok = new ButtonType("Simpan PIN & jalankan", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(CANCEL, ok);
        Optional<ButtonType> r = d.showAndWait();
        if (r.isEmpty() || r.get() != ok) return false;
        if (!PinService.isValidFormat(pin.getText())) {
            DialogUtil.showWarning("PIN tidak valid", "PIN harus " + PinService.LENGTH + " digit angka.");
            return false;
        }
        if (!pin.getText().equals(confirm.getText())) {
            DialogUtil.showWarning("PIN tidak sama", "Kedua PIN harus sama.");
            return false;
        }
        try {
            PinService.setPin(userId, pin.getText());
            return true;
        } catch (Exception e) {
            AppLog.error("Gagal menyimpan PIN", e);
            DialogUtil.showFailure("PIN tidak tersimpan");
            return false;
        }
    }

    private void editAction(PendingAction a) {
        Dialog<ButtonType> d = dialog("Edit usulan #" + a.seq(), AgentUi.toolLabel(a.tool().name())
                + ". Perubahan langsung diperiksa ulang sebelum bisa dijalankan.");
        ActionForm form = new ActionForm(a.tool(), a.input());
        ScrollPane scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(Math.min(420, form.estimatedHeight()));
        scroll.getStyleClass().add("list-scroll");
        Label problems = new Label();
        problems.setWrapText(true);
        problems.getStyleClass().add("form-error");
        problems.setPadding(new Insets(0, 20, 0, 20));
        problems.setVisible(false);
        problems.setManaged(false);
        d.getDialogPane().setContent(new VBox(6, scroll, problems));
        ButtonType save = new ButtonType("Simpan perubahan", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(CANCEL, save);

        Map<String, Object> edited = new LinkedHashMap<>();
        // Isian yang salah ditampilkan di dialog ini; dialog tetap terbuka supaya tidak ada ketikan yang hilang.
        d.getDialogPane().lookupButton(save).addEventFilter(ActionEvent.ACTION, e -> {
            List<String> errors = new ArrayList<>();
            Map<String, Object> input = form.read(errors);
            if (errors.isEmpty()) {
                edited.putAll(input);
                return;
            }
            e.consume();
            problems.setText(String.join("\n", errors));
            problems.setVisible(true);
            problems.setManaged(true);
            d.getDialogPane().getScene().getWindow().sizeToScene();
        });
        Optional<ButtonType> r = d.showAndWait();
        if (r.isEmpty() || r.get() != save) return;

        a.input().clear();
        a.input().putAll(edited);
        a.approve();
        revalidate();
    }

    /** "2.000.000" → 2000000, "1,5" → 1.5, "1.5" → 1.5 */
    static double parseNumber(String text) {
        String t = text.replace(" ", "");
        if (t.contains(",")) return Double.parseDouble(t.replace(".", "").replace(",", "."));
        if (t.matches("\\d{1,3}(\\.\\d{3})+")) return Double.parseDouble(t.replace(".", ""));
        return Double.parseDouble(t);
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
