package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.Icon;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.AgentText;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.PlanValidationException;
import com.rplbo.ukdw.todolistfix.agent.RiskLevel;
import com.rplbo.ukdw.todolistfix.agent.ToolInputs;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.agent.tools.Quotation;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.beans.value.ChangeListener;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Layar Review Plan: semua usulan agen tampil sebagai diff. Pengguna menyetujui, mengedit,
 * atau menolak tiap aksi. Aksi EXTERNAL butuh PIN. Tidak ada yang berubah sebelum tombol Jalankan.
 */
public class ReviewPlanController {

    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblCountTotal;
    @FXML private Label lblCountWrite;
    @FXML private Label lblCountExternal;
    @FXML private Label lblAgentSummary;
    @FXML private Button btnRevise;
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
    private boolean undone;

    @FXML
    public void initialize() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);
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
        btnRevise.setDisable(executing);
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
        if (a.risk() == RiskLevel.EXTERNAL) body.getChildren().add(documentPreview(a, locked));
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
            Icon glyph = new Icon(AgentUi.ICON_EDIT, 16, "btn-glyph");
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
    private Node documentPreview(PendingAction a, boolean locked) {
        VBox box = new VBox(6);
        box.getStyleClass().add("doc-preview");
        if (a.input().get("items") != null) {
            quotationPreview(box, a.input(), locked);
        } else if (a.input().get("body") != null) {
            emailPreview(box, a, locked);
        }
        return box;
    }

    private void emailPreview(VBox box, PendingAction a, boolean locked) {
        String address = ToolInputs.optStr(a.input(), "to_email");
        String name = ToolInputs.optStr(a.input(), "to_name");
        docLine(box, "Kepada", address == null ? name : name + " (" + address + ")");
        docLine(box, "Subjek", ToolInputs.optStr(a.input(), "subject"));
        box.getChildren().add(docText(String.valueOf(a.input().get("body"))));
        if (locked) {
            if (a.status() == PendingAction.Status.EXECUTED || a.status() == PendingAction.Status.FAILED) box.getChildren().add(afterRun(a));
            return;
        }
        Label delivery = new Label(delivery(address) + savedContact(a));
        delivery.setWrapText(true);
        delivery.setMinHeight(Control.USE_PREF_SIZE);
        delivery.getStyleClass().add("doc-total");
        Button edit = new Button("Edit pesan", new Icon(AgentUi.ICON_EDIT, 14, "btn-glyph"));
        edit.getStyleClass().add("btn-ghost");
        edit.setMinWidth(Region.USE_PREF_SIZE);
        edit.setOnAction(e -> editAction(a));
        box.getChildren().addAll(delivery, edit);
    }

    /** Apa yang terjadi dengan email ini bila rencananya dijalankan. */
    private String delivery(String address) {
        GmailAccount gmail = ClientMessage.gmail();
        String whatsApp = " Setelah dijalankan, pesannya juga bisa dibuka di WhatsApp.";
        if (address == null) {
            return (gmail != null ? "Disimpan sebagai draf. Isi email penerima lewat Edit pesan bila ingin langsung dikirim."
                    : "Disimpan sebagai draf. Untuk mengirimnya langsung dari sini, hubungkan Gmail di Pengaturan, tab Email.") + whatsApp;
        }
        if (gmail == null) return ClientMessage.sending(null);
        boolean quotation = actions.stream().anyMatch(x -> x.status() == PendingAction.Status.APPROVED && x.input().get("items") != null);
        return ClientMessage.sending(gmail)
                + (quotation ? " File penawaran tidak ikut terlampir." : "") + whatsApp;
    }

    /** Kontak yang baru diketik ikut mengisi kartu klien di proyeknya; kosong bila tidak ada yang berubah di sana. */
    private String savedContact(PendingAction a) {
        try {
            String project = AgentSession.executor().contactProject(actions, a, SessionHelper.getUserId());
            return project == null ? "" : " Kontaknya ikut disimpan di proyek \"" + project + "\".";
        } catch (SQLException e) {
            AppLog.error("Gagal memeriksa kontak proyek", e);
            return "";
        }
    }

    private Node afterRun(PendingAction a) {
        HBox buttons = new HBox(8);
        if (a.status() == PendingAction.Status.FAILED && a.tool().sends(a.input())) {
            Button again = new Button("Coba kirim lagi", new Icon(AgentUi.ICON_MAIL, 14, "btn-glyph"));
            again.getStyleClass().add("btn-primary");
            again.setMinWidth(Region.USE_PREF_SIZE);
            again.setOnAction(e -> {
                int userId = SessionHelper.getUserId();
                if (userId == -1 || !askPin(userId, List.of(a))) return;
                a.approve();
                execute(userId, true, List.of(a));
            });
            buttons.getChildren().add(again);
        }
        Button whatsApp = new Button("Buka di WhatsApp", new Icon(AgentUi.ICON_CHAT, 14, "btn-glyph"));
        whatsApp.getStyleClass().add("btn-ghost");
        whatsApp.setMinWidth(Region.USE_PREF_SIZE);
        whatsApp.setOnAction(e -> ClientMessage.openWhatsApp(a.input()));
        buttons.getChildren().add(whatsApp);
        return buttons;
    }

    private void quotationPreview(VBox box, Map<String, Object> input, boolean locked) {
        QuotationProfile profile;
        Quotation quotation;
        try {
            profile = QuotationProfile.find(SessionHelper.getUserId());
            quotation = Quotation.of(input, profile, LocalDate.now());
        } catch (IllegalArgumentException e) {
            return; // isian yang salah sudah dijelaskan di kotak masalah
        } catch (SQLException e) {
            AppLog.error("Gagal membaca profil penawaran", e);
            box.getChildren().add(docText("Isi penawaran tidak bisa ditampilkan. Buka ulang halaman ini."));
            return;
        }
        for (Quotation.Item item : quotation.items()) box.getChildren().add(priceLine(item.description(), item.amount(), "doc-text"));
        if (quotation.taxLabel() != null) {
            box.getChildren().add(priceLine("Subtotal", quotation.subtotal(), "doc-text"));
            box.getChildren().add(priceLine(quotation.taxLabel(), quotation.tax(), "doc-text"));
        }
        box.getChildren().add(priceLine("Total", quotation.total(), "doc-total"));
        docLine(box, "Berlaku sampai", quotation.validUntil() == null ? null : DateText.date(quotation.validUntil()));
        docLine(box, "Termin pembayaran", quotation.paymentTerms());
        docLine(box, "Catatan", quotation.notes());
        if (profile != null) {
            docLine(box, "Dari", profile.name() + ", " + profile.contact());
            docLine(box, "Pembayaran ke", profile.bankAccount());
        }
        if (locked) return;
        Button edit = new Button(profile == null ? "Isi profil penawaran" : "Ubah profil penawaran", new Icon(AgentUi.ICON_EDIT, 14, "btn-glyph"));
        edit.getStyleClass().add(profile == null ? "btn-primary" : "btn-ghost");
        edit.setMinWidth(Region.USE_PREF_SIZE);
        edit.setOnAction(e -> editProfile());
        box.getChildren().add(edit);
    }

    private void editProfile() {
        try {
            if (QuotationProfileDialog.edit(actionList.getScene().getWindow(), SessionHelper.getUserId())) revalidate();
        } catch (SQLException e) {
            AppLog.error("Gagal membaca profil penawaran", e);
            DialogUtil.showFailure("Profil penawaran tidak bisa dibuka");
        }
    }

    private static void docLine(VBox box, String label, String text) {
        if (text != null) box.getChildren().add(docText(label + ": " + text));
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
                boolean reverted = undone && a.risk() == RiskLevel.WRITE;
                badgeText = reverted ? "DIBATALKAN" : isDraft(a) ? "DRAF" : "DIJALANKAN";
                badgeClass = reverted ? "badge-slate" : isDraft(a) ? "badge-amber" : "badge-emerald";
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

    /** Email yang penerimanya kosong: aksinya berhasil, tetapi pesannya hanya disimpan dan belum sampai ke klien. */
    private static boolean isDraft(PendingAction a) {
        return a.status() == PendingAction.Status.EXECUTED && a.input().get("body") != null && !a.tool().sends(a.input());
    }

    // ------------------------------------------------------------------ validation

    private long approvedCount() {
        return actions.stream().filter(a -> a.status() == PendingAction.Status.APPROVED).count();
    }

    /** Validasi ulang usulan yang dicentang (urutan penting: tugas bisa bergantung pada proyek di atasnya). */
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

    /** Meminta agen menyusun ulang rencananya. Selama itu pengguna melihat langkahnya di halaman Agen AI. */
    @FXML
    private void handleRevise() {
        int userId = SessionHelper.getUserId();
        if (userId == -1 || AgentSession.isRunning() || AgentSession.isExecuting()) return;
        String problem = AgentSession.aiProblem();
        if (problem != null) {
            DialogUtil.showWarning("Agen belum bisa dipakai", problem);
            return;
        }
        TextArea request = new TextArea(AgentSession.feedbackDraft());
        request.setId("revisionField");
        request.setWrapText(true);
        request.setPrefRowCount(5);
        request.setPromptText("Contoh: jangan ada kerja hari Minggu, dan gabungkan tugas revisi jadi satu.");
        Label privacy = new Label("Rencana ini dan masukanmu dikirim ke Claude (Anthropic). Email dan nomor WhatsApp penerima tidak ikut dikirim.");
        privacy.setWrapText(true);
        privacy.setMinHeight(Region.USE_PREF_SIZE);
        privacy.getStyleClass().add("field-hint");
        FormDialog dialog = new FormDialog(actionList.getScene().getWindow(), "Minta agen perbaiki rencana",
                "Agen menyusun ulang rencananya sesuai masukanmu, lalu kamu meninjaunya lagi. Belum ada data yang berubah.",
                FormDialog.body(FormDialog.field("Apa yang perlu diubah?", request), privacy));
        dialog.startAt(request);
        if (!dialog.ask("Minta agen perbaiki", () -> request.getText().isBlank() ? "Tulis dulu apa yang perlu diubah." : null)) return;
        AgentSession.revise(request.getText().trim(), userId);
        ShellSupport.agent();
    }

    @FXML
    private void handleExecute() {
        int userId = SessionHelper.getUserId();
        long approved = approvedCount();
        if (approved == 0 || userId == -1) return;

        boolean needsPin = actions.stream().anyMatch(a -> a.status() == PendingAction.Status.APPROVED && a.risk().needsPin());
        boolean pinVerified = false;
        if (needsPin) {
            pinVerified = askPin(userId, actions);
            if (!pinVerified) return;
        } else if (!DialogUtil.showConfirm("Jalankan " + approved + " aksi?",
                "Perubahan disimpan sekaligus: bila satu gagal, semuanya dibatalkan. Kamu masih bisa membatalkannya setelah itu.", "Jalankan")) {
            return;
        }

        execute(userId, pinVerified);
    }

    void execute(int userId, boolean pinVerified) { execute(userId, pinVerified, actions); }

    /** Menjalankan rencana di background thread; layar terkunci lewat {@link #refresh()} sampai selesai. */
    private void execute(int userId, boolean pinVerified, List<PendingAction> plan) {
        PlanExecutor executor = AgentSession.executor();
        String runId = run.runId();
        boolean again = AgentSession.isExecuted();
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
            if (again) plan.forEach(a -> a.setStatus(PendingAction.Status.FAILED));
            // Tidak ada yang dijalankan; masalah validasi tampil lagi di layar lewat refresh().
            if (!AgentSession.finishExecution(execution, false)) return;
            if (again) {
                DialogUtil.showError("Email belum terkirim", task.getException() instanceof PlanValidationException p
                        ? String.join("\n", p.problems()) : AgentUi.problemText(task.getException()));
            } else if (!validation) {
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
        List<String> drafts = actions.stream().filter(ReviewPlanController::isDraft)
                .map(a -> ToolInputs.optStr(a.input(), "to_name")).toList();

        resultBox.setVisible(true);
        resultBox.setManaged(true);
        resultBox.getStyleClass().removeAll("result-ok", "result-fail");
        resultBox.getStyleClass().add(success && (undone || drafts.isEmpty()) ? "result-ok" : "result-fail");
        boolean dataSaved = actions.stream().anyMatch(a ->
                a.status() == PendingAction.Status.EXECUTED && a.risk() == RiskLevel.WRITE);
        boolean onlySending = actions.stream().filter(a -> a.status() == PendingAction.Status.FAILED).allMatch(a -> a.tool().sends(a.input()));
        lblResultTitle.setText(undone ? "Perubahan sudah dibatalkan"
                : success ? (drafts.isEmpty() ? "Rencana berhasil dijalankan" : "Rencana dijalankan, tapi email belum terkirim")
                : onlySending ? (dataSaved ? "Perubahan tersimpan, tapi email belum terkirim" : "Email belum terkirim")
                : dataSaved ? "Perubahan tersimpan, tapi dokumen gagal dibuat"
                : executed == 0 ? "Rencana gagal dijalankan" : "Sebagian rencana gagal");
        lblResultText.setText(executed + " dijalankan · " + failed + " gagal · " + rejected + " ditolak. "
                + (undone ? "Data dikembalikan seperti sebelum agen dijalankan."
                : success ? (drafts.isEmpty() ? "Semua keputusan tercatat di log aktivitas agen."
                        : "Email ke " + String.join(", ", drafts) + " baru disimpan sebagai draf, karena email penerimanya kosong. "
                        + "Untuk mengirimnya, buka proyeknya di menu Proyek, lalu klik Tulis pesan.")
                : (dataSaved ? "" : "Tidak ada data yang berubah. ") + "Penyebabnya tertulis di aksi yang gagal."));

        problemBox.setVisible(false);
        problemBox.setManaged(false);
        btnExecute.setVisible(false);
        btnExecute.setManaged(false);
        btnSelectAll.setDisable(true);
        btnSelectNone.setDisable(true);
        btnRevise.setVisible(false);
        btnRevise.setManaged(false);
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
                "Semua perubahan data dari rencana ini dikembalikan. File yang sudah dibuat dan email yang sudah terkirim tidak ikut dibatalkan.", "Batalkan perubahan")) {
            return;
        }
        try {
            int count = AgentSession.executor().undoRun(run.runId(), SessionHelper.getUserId());
            undone = true;
            showExecutedState();
            DialogUtil.showSuccess("Perubahan dibatalkan", count + " aksi berhasil dibatalkan.");
        } catch (Exception e) {
            AppLog.error("Pembatalan gagal", e);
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
        btnRevise.setVisible(false);
        btnRevise.setManaged(false);
        lblSelection.setText("");
    }

    // ------------------------------------------------------------------ dialogs

    /** @return true bila PIN-nya benar. */
    private boolean askPin(int userId, List<PendingAction> plan) {
        List<String> recipients = plan.stream().filter(a -> a.tool().sends(a.input()))
                .filter(a -> a.status() == PendingAction.Status.APPROVED || a.status() == PendingAction.Status.FAILED)
                .map(a -> ToolInputs.optStr(a.input(), "to_email")).toList();
        try {
            return PinDialog.approve(actionList.getScene().getWindow(), userId, recipients);
        } catch (Exception e) {
            AppLog.error("Gagal membaca PIN", e);
            DialogUtil.showFailure("PIN tidak bisa diperiksa");
            return false;
        }
    }

    private void editAction(PendingAction a) {
        ActionForm form = new ActionForm(a.tool(), a.input());
        ScrollPane scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(Math.min(420, form.estimatedHeight()));
        scroll.getStyleClass().add("list-scroll");
        Map<String, Object> edited = new LinkedHashMap<>();
        boolean saved = new FormDialog(actionList.getScene().getWindow(), "Edit usulan #" + a.seq(), AgentUi.toolLabel(a.tool().name())
                + ". Perubahan langsung diperiksa ulang sebelum bisa dijalankan.", scroll).ask("Simpan perubahan", () -> {
            List<String> errors = new ArrayList<>();
            Map<String, Object> input = form.read(errors);
            if (!errors.isEmpty()) return String.join("\n", errors);
            edited.putAll(input);
            return null;
        });
        if (!saved) return;

        a.edit(edited);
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
