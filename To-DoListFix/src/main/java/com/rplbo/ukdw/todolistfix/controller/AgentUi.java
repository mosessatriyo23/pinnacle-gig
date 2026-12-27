package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.RiskLevel;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

import java.util.Map;

/** Ikon, nama tool, dan badge risiko yang dipakai layar agen. */
final class AgentUi {

    private AgentUi() {}

    static final String ICON_PLAY = "M7 5l12 7-12 7z";
    static final String ICON_LIST = "M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01";
    static final String ICON_EYE = "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z";
    static final String ICON_PAUSE = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM10 9v6M14 9v6";
    static final String ICON_STOP = "M7 7h10v10H7z";
    static final String ICON_ALERT = "M12 3l9.5 17h-19zM12 10v4M12 17.5h.01";
    static final String ICON_CHAT = "M4 5h16v11H9l-5 4z";
    static final String ICON_CHECK = "M5 12.5l4.5 4.5L19 7.5";
    static final String ICON_X = "M6 6l12 12M18 6L6 18";
    static final String ICON_EDIT = "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4";
    static final String ICON_FOLDER = "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z";
    static final String ICON_PLUS = "M12 5v14M5 12h14";
    static final String ICON_SHIFT = "M4 12h14M14 7l5 5-5 5";
    static final String ICON_FILE = "M6 3h8l5 5v13H6zM14 3v5h5M9 13h7M9 17h5";
    static final String ICON_MAIL = "M3 6h18v12H3zM3 7l9 6 9-6";
    static final String ICON_LOCK = "M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3";

    private static final Map<String, String> LABELS = Map.of(
            "extract_brief", "Membaca brief klien",
            "submit_plan", "Menyusun rencana",
            "list_projects", "Membaca daftar proyek",
            "list_tasks", "Membaca daftar task",
            "check_capacity", "Mengecek kapasitas mingguan",
            "create_project", "Buat proyek baru",
            "create_task", "Buat task",
            "reschedule_task", "Geser deadline task",
            "generate_quotation", "Buat penawaran harga",
            "draft_client_email", "Draf email ke klien");

    /** Penyebab gagal yang boleh dibaca pengguna. Pesan teknis (SQL, file) cukup ada di log. */
    static String problemText(Throwable e) {
        return e instanceof IllegalStateException && e.getMessage() != null ? e.getMessage()
                : "Tidak ada data yang berubah. Coba lagi." + AppLog.locationHint();
    }

    static String toolLabel(String tool) {
        if (tool == null) return "";
        return LABELS.getOrDefault(tool, tool);
    }

    /** Kategori diff untuk layar Review Plan. */
    static String diffKind(String tool) {
        if (tool == null) return "new";
        if (tool.startsWith("reschedule")) return "shift";
        if (tool.startsWith("create")) return "new";
        return "external";
    }

    static String toolIcon(String tool) {
        if (tool == null) return ICON_CHECK;
        return switch (tool) {
            case "create_project" -> ICON_FOLDER;
            case "create_task" -> ICON_PLUS;
            case "reschedule_task" -> ICON_SHIFT;
            case "generate_quotation" -> ICON_FILE;
            case "draft_client_email" -> ICON_MAIL;
            default -> ICON_EYE;
        };
    }

    static StackPane iconChip(String svg, String tone) {
        SVGPath path = new SVGPath();
        path.setContent(svg);
        path.getStyleClass().add("chip-glyph");
        path.setScaleX(0.8);
        path.setScaleY(0.8);
        StackPane chip = new StackPane(path);
        chip.getStyleClass().addAll("chip-icon", "chip-" + tone);
        return chip;
    }

    static Label riskBadge(RiskLevel risk) {
        if (risk == null) return null;
        Label badge = new Label(switch (risk) {
            case READ -> "OTOMATIS";
            case WRITE -> "BUTUH APPROVE";
            case EXTERNAL -> "APPROVE + PIN";
        });
        badge.getStyleClass().addAll("badge", switch (risk) {
            case READ -> "badge-sky";
            case WRITE -> "badge-amber";
            case EXTERNAL -> "badge-pink";
        });
        badge.setMinWidth(Label.USE_PREF_SIZE);
        return badge;
    }
}
