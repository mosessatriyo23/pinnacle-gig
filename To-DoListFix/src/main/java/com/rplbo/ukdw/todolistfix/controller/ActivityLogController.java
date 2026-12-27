package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.agent.AgentText;
import com.rplbo.ukdw.todolistfix.agent.RiskLevel;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

import java.awt.Desktop;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Log Aktivitas: semua keputusan atas usulan agen (dijalankan, ditolak, gagal, dibatalkan),
 * dikelompokkan per rencana, dan bisa dibatalkan per aksi atau per rencana.
 */
public class ActivityLogController {

    private static final int LIMIT = 300;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    @FXML private Label lblname;
    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblCountRuns;
    @FXML private Label lblCountExecuted;
    @FXML private Label lblCountRejected;
    @FXML private Label lblCountUndone;
    @FXML private HBox filterBar;
    @FXML private VBox logList;

    /** Satu baris agent_log. */
    record Entry(int id, String runId, String tool, RiskLevel risk, String summary, String status,
                 String result, boolean hasUndo, LocalDateTime at) {
        boolean undoable() { return "EXECUTED".equals(status) && hasUndo; }
    }

    private final ToggleGroup filter = new ToggleGroup();
    private List<Entry> entries = List.of();

    @FXML
    public void initialize() {
        ShellSupport.init(lblname, lblJmMntDtk, lblTglBlnThn);
        String[][] filters = {{"ALL", "Semua"}, {"EXECUTED", "Dijalankan"}, {"REJECTED", "Ditolak"},
                {"UNDONE", "Dibatalkan"}, {"FAILED", "Gagal"}};
        for (String[] f : filters) {
            ToggleButton b = new ToggleButton(f[1]);
            b.setUserData(f[0]);
            b.setToggleGroup(filter);
            b.getStyleClass().add("filter-chip");
            b.setMnemonicParsing(false);
            filterBar.getChildren().add(b);
        }
        filter.selectToggle(filter.getToggles().get(0));
        // Jangan biarkan tidak ada filter terpilih.
        filter.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) filter.selectToggle(was);
            else render();
        });
        reload();
    }

    private void reload() {
        int userId = SessionHelper.getUserId();
        List<Entry> list = new ArrayList<>();
        if (userId != -1) {
            String sql = "SELECT id, run_id, tool_name, risk, summary, status, result, undo_json IS NOT NULL, created_at "
                    + "FROM agent_log WHERE user_id = ? ORDER BY id DESC LIMIT " + LIMIT;
            try (Connection c = DatabaseUtil.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        RiskLevel risk;
                        try { risk = RiskLevel.valueOf(rs.getString(4)); } catch (Exception e) { risk = RiskLevel.WRITE; }
                        LocalDateTime at;
                        try { at = LocalDateTime.parse(rs.getString(9)); } catch (Exception e) { at = null; }
                        list.add(new Entry(rs.getInt(1), rs.getString(2), rs.getString(3), risk, rs.getString(5),
                                rs.getString(6), rs.getString(7), rs.getBoolean(8), at));
                    }
                }
            } catch (Exception e) {
                AppLog.error("Gagal membaca log aktivitas", e);
                DialogUtil.showFailure("Log aktivitas tidak bisa dibaca");
            }
        }
        entries = list;
        lblCountRuns.setText(list.stream().map(Entry::runId).distinct().count() + " rencana agen");
        lblCountExecuted.setText(count("EXECUTED") + " dijalankan");
        lblCountRejected.setText(count("REJECTED") + " ditolak");
        lblCountUndone.setText(count("UNDONE") + " dibatalkan");
        render();
    }

    private long count(String status) {
        return entries.stream().filter(e -> status.equals(e.status())).count();
    }

    private void render() {
        String wanted = filter.getSelectedToggle() == null ? "ALL" : (String) filter.getSelectedToggle().getUserData();
        Map<String, List<Entry>> runs = new LinkedHashMap<>();
        for (Entry e : entries) runs.computeIfAbsent(e.runId() == null ? "-" : e.runId(), k -> new ArrayList<>()).add(e);

        logList.getChildren().clear();
        LocalDate lastDay = null;
        for (Map.Entry<String, List<Entry>> run : runs.entrySet()) {
            List<Entry> all = new ArrayList<>(run.getValue());
            all.sort((a, b) -> Integer.compare(a.id(), b.id()));
            List<Entry> shown = "ALL".equals(wanted) ? all : all.stream().filter(e -> wanted.equals(e.status())).toList();
            if (shown.isEmpty()) continue;
            LocalDateTime at = all.get(0).at();
            LocalDate day = at == null ? null : at.toLocalDate();
            if (day != null && !day.equals(lastDay)) {
                Label dayLabel = new Label(dayText(day));
                dayLabel.getStyleClass().add("log-day");
                logList.getChildren().add(dayLabel);
                lastDay = day;
            }
            logList.getChildren().add(runCard(run.getKey(), all, shown));
        }
        if (logList.getChildren().isEmpty()) {
            VBox empty = new VBox(6);
            empty.setAlignment(Pos.CENTER);
            empty.getStyleClass().add("log-empty");
            Label title = new Label(entries.isEmpty() ? "Belum ada aktivitas agen" : "Tidak ada aksi dengan status ini");
            title.getStyleClass().add("card-title");
            Label hint = new Label(entries.isEmpty()
                    ? "Setiap usulan yang kamu setujui atau tolak di Tinjau Rencana akan tercatat di sini."
                    : "Pilih filter lain untuk melihat aksi lainnya.");
            hint.getStyleClass().add("field-hint");
            hint.setWrapText(true);
            empty.getChildren().addAll(AgentUi.iconChip(AgentUi.ICON_LIST, "indigo"), title, hint);
            if (entries.isEmpty()) {
                Button go = new Button("Buka Agen AI");
                go.getStyleClass().add("btn-primary");
                go.setOnAction(e -> ShellSupport.agent());
                empty.getChildren().add(go);
            }
            logList.getChildren().add(empty);
        }
    }

    private static String dayText(LocalDate day) {
        LocalDate today = LocalDate.now();
        if (day.equals(today)) return "Hari ini";
        if (day.equals(today.minusDays(1))) return "Kemarin";
        return DateText.fullDate(day);
    }

    private Node runCard(String runId, List<Entry> all, List<Entry> shown) {
        LocalDateTime at = all.get(0).at();
        Label title = new Label("Rencana agen");
        title.getStyleClass().add("action-title");
        Label time = new Label(at == null ? "" : at.format(TIME));
        time.getStyleClass().add("trace-time");
        long executed = all.stream().filter(e -> "EXECUTED".equals(e.status())).count();
        long rejected = all.stream().filter(e -> "REJECTED".equals(e.status())).count();
        long undone = all.stream().filter(e -> "UNDONE".equals(e.status())).count();
        long failed = all.stream().filter(e -> "FAILED".equals(e.status())).count();
        StringBuilder meta = new StringBuilder(all.size() + " aksi · " + executed + " dijalankan");
        if (rejected > 0) meta.append(" · ").append(rejected).append(" ditolak");
        if (undone > 0) meta.append(" · ").append(undone).append(" dibatalkan");
        if (failed > 0) meta.append(" · ").append(failed).append(" gagal");
        Label metaLabel = new Label(meta.toString());
        metaLabel.getStyleClass().add("field-hint");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox head = new HBox(10, AgentUi.iconChip(AgentUi.ICON_PLAY, "violet"), new VBox(1, title, metaLabel), spacer, time);
        head.setAlignment(Pos.CENTER_LEFT);

        long undoableCount = all.stream().filter(Entry::undoable).count();
        if (undoableCount > 1) {
            Button undoRun = new Button("Batalkan semua");
            undoRun.getStyleClass().addAll("btn-soft-rose", "btn-sm");
            undoRun.setTooltip(new Tooltip("Batalkan " + undoableCount + " perubahan dari rencana ini"));
            undoRun.setOnAction(e -> undoRun(runId, undoableCount));
            head.getChildren().add(undoRun);
        }

        VBox card = new VBox(8, head);
        card.getStyleClass().add("log-run");
        for (Entry e : shown) card.getChildren().add(row(e));
        return card;
    }

    private Node row(Entry e) {
        String[] badge = switch (e.status()) {
            case "EXECUTED" -> new String[]{"DIJALANKAN", "badge-emerald"};
            case "REJECTED" -> new String[]{"DITOLAK", "badge-slate"};
            case "UNDONE" -> new String[]{"DIBATALKAN", "badge-amber"};
            case "FAILED" -> new String[]{"GAGAL", "badge-rose"};
            default -> new String[]{e.status(), "badge-slate"};
        };
        Label status = new Label(badge[0]);
        status.getStyleClass().addAll("badge", badge[1]);
        status.setMinWidth(Control.USE_PREF_SIZE);

        Label title = new Label(AgentUi.toolLabel(e.tool()));
        title.getStyleClass().add("log-title");
        HBox head = new HBox(8, title, status, AgentUi.riskBadge(e.risk()));
        head.setAlignment(Pos.CENTER_LEFT);

        Label summary = new Label(AgentText.readable(e.summary()));
        summary.setWrapText(true);
        summary.setMinHeight(Control.USE_PREF_SIZE);
        summary.getStyleClass().add("action-summary");
        VBox body = new VBox(3, head, summary);
        if (e.result() != null && !e.result().isBlank() && !"REJECTED".equals(e.status())) {
            Label result = new Label(AgentText.readable(e.result()));
            result.setWrapText(true);
            result.setMinHeight(Control.USE_PREF_SIZE);
            result.getStyleClass().add("action-meta");
            body.getChildren().add(result);
        }
        body.setMinWidth(0);
        HBox.setHgrow(body, Priority.ALWAYS);

        String kind = AgentUi.diffKind(e.tool());
        String tone = switch (e.status()) {
            case "REJECTED" -> "slate";
            case "FAILED" -> "rose";
            case "UNDONE" -> "amber";
            default -> "external".equals(kind) ? "pink" : "emerald";
        };
        HBox row = new HBox(12, AgentUi.iconChip(AgentUi.toolIcon(e.tool()), "slate".equals(tone) ? "indigo" : tone), body);
        row.setAlignment(Pos.TOP_LEFT);
        row.getStyleClass().addAll("log-row", "log-" + tone);

        Path file = outputFile(e);
        if (file != null) {
            Button open = iconButton(AgentUi.ICON_FILE, "Buka file", false);
            open.setOnAction(ev -> openFile(e));
            row.getChildren().add(open);
        }
        if (e.undoable()) {
            Button undo = iconButton(ICON_UNDO, "Batalkan aksi ini", true);
            undo.setOnAction(ev -> undoAction(e));
            row.getChildren().add(undo);
        }
        return row;
    }

    private static final String ICON_UNDO = "M9 14L4 9l5-5M4 9h10a6 6 0 0 1 0 12h-3";

    private static Button iconButton(String svg, String tip, boolean danger) {
        SVGPath glyph = new SVGPath();
        glyph.setContent(svg);
        glyph.getStyleClass().add("btn-glyph");
        glyph.setScaleX(0.7);
        glyph.setScaleY(0.7);
        Button b = new Button();
        b.setGraphic(glyph);
        b.getStyleClass().add(danger ? "btn-icon-danger" : "btn-icon");
        b.setTooltip(new Tooltip(tip));
        b.setAccessibleText(tip);
        return b;
    }

    /**
     * File penawaran atau draf email yang dibuat aksi EXTERNAL, bila masih ada. Alamatnya berasal dari teks di
     * database, jadi hanya dokumen yang benar-benar berada di folder output aplikasi yang diterima.
     */
    static Path outputFile(Entry e) {
        if (e.risk() != RiskLevel.EXTERNAL || !"EXECUTED".equals(e.status()) || e.result() == null) return null;
        int idx = e.result().indexOf(": ");
        if (idx < 0) return null;
        try {
            // toRealPath menguraikan ".." dan symlink sebelum foldernya dibandingkan.
            Path file = Path.of(e.result().substring(idx + 2).trim()).toRealPath();
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            boolean document = name.endsWith(".html") || name.endsWith(".txt");
            boolean ours = file.startsWith(AgentSession.executor().outputDir().toRealPath());
            return document && ours && Files.isRegularFile(file) ? file : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private void openFile(Entry e) {
        Path file = outputFile(e); // diperiksa lagi: file bisa berubah sejak layar dibuka
        if (file == null) {
            DialogUtil.showWarning("File tidak ditemukan", "File ini sudah dipindahkan, diganti, atau dihapus.");
            reload();
            return;
        }
        if (!Desktop.isDesktopSupported()) {
            DialogUtil.showWarning("File tidak bisa dibuka dari sini", "Buka lewat File Explorer: " + file);
            return;
        }
        // Desktop.open bisa lambat; jangan blok thread UI.
        Thread t = new Thread(() -> {
            try {
                Desktop.getDesktop().open(file.toFile());
            } catch (Exception ex) {
                AppLog.error("Gagal membuka file hasil", ex);
                javafx.application.Platform.runLater(() ->
                        DialogUtil.showError("File tidak bisa dibuka", "Buka lewat File Explorer: " + file));
            }
        }, "open-file");
        t.setDaemon(true);
        t.start();
    }

    private void undoAction(Entry e) {
        if (!DialogUtil.showConfirm("Batalkan aksi ini?",
                AgentUi.toolLabel(e.tool()) + ": " + AgentText.readable(e.summary()) + "\nData dikembalikan seperti sebelum aksi dijalankan.", "Batalkan aksi")) {
            return;
        }
        try {
            AgentSession.executor().undoAction(e.id(), SessionHelper.getUserId());
            reload();
        } catch (Exception ex) {
            AppLog.error("Pembatalan gagal", ex);
            DialogUtil.showError("Tidak bisa dibatalkan", AgentUi.problemText(ex));
        }
    }

    private void undoRun(String runId, long count) {
        if (!DialogUtil.showConfirm("Batalkan semua perubahan?",
                count + " perubahan dari rencana ini dikembalikan. File penawaran atau draf email tidak ikut terhapus.", "Batalkan semua")) {
            return;
        }
        try {
            AgentSession.executor().undoRun(runId, SessionHelper.getUserId());
            reload();
        } catch (Exception ex) {
            AppLog.error("Pembatalan gagal", ex);
            DialogUtil.showError("Tidak bisa dibatalkan", AgentUi.problemText(ex));
        }
    }

    @FXML private void handleRefresh() { reload(); }

    @FXML private void handleHomeClick(MouseEvent e) { ShellSupport.home(); }
    @FXML private void handleAgentClick(MouseEvent e) { ShellSupport.agent(); }
    @FXML private void handleLogClick(MouseEvent e) { ShellSupport.activity(); }
    @FXML private void handleSemuaTugasClick(MouseEvent e) { ShellSupport.tasks(); }
    @FXML private void handleKategoriClick(MouseEvent e) { ShellSupport.categories(); }
    @FXML private void handlePrioritasClick(MouseEvent e) { ShellSupport.priorities(); }
    @FXML private void handleLogoutClick(MouseEvent e) { ShellSupport.logout(); }
    @FXML private void handleExitClick(MouseEvent e) { ShellSupport.exit(); }
}
