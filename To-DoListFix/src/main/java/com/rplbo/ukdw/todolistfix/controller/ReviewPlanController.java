package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanValidationException;
import com.rplbo.ukdw.todolistfix.agent.RiskLevel;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.PinService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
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
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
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
import java.util.Set;

/**
 * Layar Review Plan: semua usulan agen tampil sebagai diff. Pengguna menyetujui, mengedit,
 * atau menolak tiap aksi. Aksi EXTERNAL butuh PIN. Tidak ada yang berubah sebelum tombol Jalankan.
 */
public class ReviewPlanController {

    private static final int MAX_PIN_ATTEMPTS = 3;
    private static final Set<String> LONG_TEXT = Set.of("description", "body", "notes", "reason");
    private static final Map<String, String> FIELD_LABELS = Map.ofEntries(
            Map.entry("title", "Judul task"), Map.entry("deadline", "Deadline (YYYY-MM-DD)"),
            Map.entry("estimated_hours", "Estimasi jam"), Map.entry("project_name", "Proyek"),
            Map.entry("description", "Deskripsi"), Map.entry("priority", "Prioritas"),
            Map.entry("name", "Nama proyek"), Map.entry("client_name", "Nama klien"),
            Map.entry("fee", "Fee (Rp)"), Map.entry("revision_quota", "Kuota revisi"),
            Map.entry("scope", "Scope (satu per baris)"), Map.entry("task_id", "ID task"),
            Map.entry("new_deadline", "Deadline baru (YYYY-MM-DD)"), Map.entry("reason", "Alasan"),
            Map.entry("valid_until", "Berlaku sampai (YYYY-MM-DD)"), Map.entry("notes", "Catatan"),
            Map.entry("to_name", "Penerima"), Map.entry("subject", "Subjek"),
            Map.entry("body", "Isi email"), Map.entry("items", "Rincian harga"));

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
        revalidate();
        if (AgentSession.isExecuted()) showExecutedState(null);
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
                problems = List.of("Tidak bisa memeriksa rencana: " + e.getMessage());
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
                "Perubahan akan disimpan ke database dalam satu transaksi. Kamu masih bisa membatalkannya dengan Undo.")) {
            return;
        }

        try {
            boolean ok = AgentSession.executor().execute(run.runId(), actions, userId, pinVerified);
            AgentSession.setExecuted(true);
            showExecutedState(ok);
        } catch (PlanValidationException e) {
            problemBox.setVisible(true);
            problemBox.setManaged(true);
            lblProblems.setText(String.join("\n", e.problems()));
        } catch (Exception e) {
            DialogUtil.showError("Gagal menjalankan rencana", e.getMessage());
        }
    }

    private void showExecutedState(Boolean ok) {
        long executed = actions.stream().filter(a -> a.status() == PendingAction.Status.EXECUTED).count();
        long failed = actions.stream().filter(a -> a.status() == PendingAction.Status.FAILED).count();
        long rejected = actions.stream().filter(a -> a.status() == PendingAction.Status.REJECTED).count();
        boolean success = ok != null ? ok : failed == 0;

        resultBox.setVisible(true);
        resultBox.setManaged(true);
        resultBox.getStyleClass().removeAll("result-ok", "result-fail");
        resultBox.getStyleClass().add(success ? "result-ok" : "result-fail");
        lblResultTitle.setText(undone ? "Perubahan sudah dibatalkan"
                : success ? "Rencana berhasil dijalankan" : "Sebagian rencana gagal");
        lblResultText.setText(executed + " dijalankan · " + failed + " gagal · " + rejected + " ditolak. "
                + (undone ? "Data dikembalikan seperti sebelum agen dijalankan."
                : "Semua keputusan tercatat di log aktivitas agen."));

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
                "Semua perubahan database dari rencana ini dikembalikan. File penawaran atau draf email yang sudah dibuat tidak ikut terhapus.")) {
            return;
        }
        try {
            int count = AgentSession.executor().undoRun(run.runId(), SessionHelper.getUserId());
            undone = true;
            showExecutedState(null);
            DialogUtil.showSuccess("Perubahan dibatalkan", count + " aksi berhasil dibatalkan.");
        } catch (Exception e) {
            DialogUtil.showError("Undo gagal", e.getMessage());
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
            DialogUtil.showError("PIN", "Tidak bisa membaca PIN: " + e.getMessage());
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
        VBox content = new VBox(8, pin);
        content.setPadding(new Insets(6, 20, 6, 20));
        d.getDialogPane().setContent(content);
        ButtonType ok = new ButtonType("Setujui & jalankan", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ok);
        pin.requestFocus();
        Optional<ButtonType> r = d.showAndWait();
        if (r.isEmpty() || r.get() != ok) return false;
        try {
            if (PinService.verify(userId, pin.getText())) {
                pinAttempts = 0;
                return true;
            }
        } catch (Exception e) {
            DialogUtil.showError("PIN", e.getMessage());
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
        PasswordField confirm = new PasswordField();
        confirm.setPromptText("Ulangi PIN");
        VBox content = new VBox(8, pin, confirm);
        content.setPadding(new Insets(6, 20, 6, 20));
        d.getDialogPane().setContent(content);
        ButtonType ok = new ButtonType("Simpan PIN & jalankan", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ok);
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
            DialogUtil.showError("PIN", "Gagal menyimpan PIN: " + e.getMessage());
            return false;
        }
    }

    /** Form edit dibuat dari skema input tool, jadi semua tool bisa diedit tanpa kode khusus. */
    @SuppressWarnings("unchecked")
    private void editAction(PendingAction a) {
        Dialog<ButtonType> d = dialog("Edit usulan #" + a.seq(), AgentUi.toolLabel(a.tool().name())
                + ". Perubahan langsung diperiksa ulang sebelum bisa dijalankan.");
        VBox form = new VBox(10);
        form.setPadding(new Insets(6, 20, 6, 20));
        form.setPrefWidth(460);
        Map<String, Node> controls = new LinkedHashMap<>();

        // Field wajib dulu (urutan skema), lalu field opsional.
        List<String> keys = new ArrayList<>(a.tool().required());
        a.tool().properties().keySet().stream().filter(k -> !keys.contains(k)).sorted().forEach(keys::add);

        for (String key : keys) {
            Map<String, Object> schema = (Map<String, Object>) a.tool().properties().get(key);
            if (schema == null) continue;
            String type = String.valueOf(schema.get("type"));
            Object value = a.input().get(key);
            boolean stringArray = "array".equals(type) && schema.get("items") instanceof Map<?, ?> items
                    && "string".equals(items.get("type"));

            Label label = new Label(FIELD_LABELS.getOrDefault(key, key) + (a.tool().required().contains(key) ? " *" : ""));
            label.getStyleClass().add("field-label");
            Node control;
            if ("boolean".equals(type)) {
                CheckBox cb = new CheckBox(String.valueOf(schema.getOrDefault("description", "")));
                cb.setSelected(Boolean.TRUE.equals(value));
                control = cb;
            } else if ("array".equals(type) && !stringArray) {
                Label ro = new Label("Diatur oleh agen (" + (value instanceof List<?> l ? l.size() : 0) + " item).");
                ro.getStyleClass().add("field-hint");
                control = ro;
            } else if (stringArray || LONG_TEXT.contains(key)) {
                TextArea area = new TextArea(stringArray && value instanceof List<?> l
                        ? String.join("\n", l.stream().map(String::valueOf).toList()) : display(value));
                area.setWrapText(true);
                area.setPrefRowCount(stringArray ? 3 : 4);
                if (stringArray) area.setPromptText("Satu item per baris");
                control = area;
            } else {
                TextField field = new TextField(display(value));
                field.setPromptText(String.valueOf(schema.getOrDefault("description", "")));
                control = field;
            }
            controls.put(key, control);
            form.getChildren().add(new VBox(4, label, control));
        }

        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(form);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(Math.min(420, 70 * controls.size()));
        scroll.getStyleClass().add("list-scroll");
        d.getDialogPane().setContent(scroll);
        ButtonType save = new ButtonType("Simpan perubahan", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, save);
        Optional<ButtonType> r = d.showAndWait();
        if (r.isEmpty() || r.get() != save) return;

        List<String> errors = new ArrayList<>();
        for (Map.Entry<String, Node> c : controls.entrySet()) {
            String key = c.getKey();
            Map<String, Object> schema = (Map<String, Object>) a.tool().properties().get(key);
            String type = String.valueOf(schema.get("type"));
            Node control = c.getValue();
            if (control instanceof CheckBox cb) {
                a.input().put(key, cb.isSelected());
                continue;
            }
            if (!(control instanceof TextInputControl input)) continue;
            String text = input.getText() == null ? "" : input.getText().trim();
            if (text.isEmpty()) {
                a.input().remove(key);
                continue;
            }
            try {
                switch (type) {
                    case "integer" -> a.input().put(key, Long.parseLong(text.replace(".", "").replace(",", "")));
                    case "number" -> a.input().put(key, parseNumber(text));
                    case "array" -> a.input().put(key, text.lines().map(String::trim).filter(s -> !s.isEmpty()).toList());
                    default -> a.input().put(key, text);
                }
            } catch (NumberFormatException e) {
                errors.add(key + " harus berupa angka");
            }
        }
        if (!errors.isEmpty()) DialogUtil.showWarning("Sebagian isian tidak disimpan", String.join("\n", errors));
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

    private static String display(Object value) {
        if (value == null) return "";
        if (value instanceof Double d && d == Math.rint(d)) return String.valueOf(d.longValue());
        return String.valueOf(value);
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
