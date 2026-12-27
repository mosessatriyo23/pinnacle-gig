package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.Label;
import javafx.util.Duration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Bagian bersama layar ber-sidebar: navigasi, nama pengguna, dan jam. */
final class ShellSupport {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private ShellSupport() {}

    static void init(Label lblName, Label lblTime, Label lblDate) {
        int userId = SessionHelper.getUserId();
        if (lblName != null) lblName.setText(userId == -1 ? "Tamu" : username(userId));
        startClock(lblTime, lblDate);
    }

    /** Jam di topbar. Memakai Timeline di FX thread dan berhenti sendiri saat layarnya dilepas. */
    static void startClock(Label lblTime, Label lblDate) {
        if (lblTime == null || lblDate == null) return;
        Runnable tick = () -> {
            LocalDateTime now = LocalDateTime.now();
            lblTime.setText(now.format(TIME));
            lblDate.setText(DateText.date(now.toLocalDate()));
        };
        tick.run();
        Timeline clock = new Timeline(new KeyFrame(Duration.seconds(1), e -> tick.run()));
        clock.setCycleCount(Animation.INDEFINITE);
        clock.play();
        lblTime.sceneProperty().addListener((obs, old, scene) -> { if (scene == null) clock.stop(); });
    }

    private static String username(int userId) {
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT username FROM users WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : "Pengguna";
            }
        } catch (Exception e) {
            AppLog.error("Gagal membaca nama pengguna", e);
            return "Pengguna";
        }
    }

    static void go(String fxmlBaseName, String title) {
        try {
            ToDoListApplication.setRoot(fxmlBaseName, title, false);
        } catch (Exception e) {
            AppLog.error("Gagal membuka halaman " + fxmlBaseName, e);
            DialogUtil.showFailure("Halaman tidak bisa dibuka");
        }
    }

    static void home()       { go("todolist", "Pinnacle"); }
    static void tasks()      { go("semuatugas", "Pinnacle - Semua Tugas"); }
    static void categories() { go("kategori", "Pinnacle - Proyek"); }
    static void priorities() { go("prioritas", "Pinnacle - Prioritas"); }
    static void agent()      { go("agent", "Pinnacle - Agen AI"); }
    static void review()     { go("reviewplan", "Pinnacle - Tinjau Rencana"); }
    static void activity()   { go("activitylog", "Pinnacle - Log Aktivitas"); }

    static void account()    { go("akun", "Pinnacle - Akun & privasi"); }

    static void logout() {
        SessionHelper.clearUserId();
        AgentSession.clear();
        go("login", "Pinnacle - Masuk");
    }

    static void exit() {
        ToDoListApplication.requestExit();
    }
}
