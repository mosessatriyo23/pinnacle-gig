package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.UserProfile;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Circle;

import java.io.ByteArrayInputStream;
import java.sql.SQLException;

/** Kartu di bawah sidebar: foto, nama, dan pekerjaan pengguna yang sedang masuk. */
public final class UserCard {

    /** Sama dengan ukuran .avatar di styles.css. */
    private static final double SIZE = 34;

    private UserCard() {}

    /** Mengisi kartu di layar ini, bila ada. */
    public static void show(Parent root) {
        Node card = root.lookup(".user-card");
        if (card == null) return;
        int userId = SessionHelper.getUserId();
        UserProfile profile = null;
        try {
            if (userId != -1) profile = UserProfile.find(userId);
        } catch (SQLException e) {
            AppLog.error("Gagal membaca profil", e);
        }
        ((Label) card.lookup(".user-name")).setText(userId == -1 ? "Tamu" : profile == null ? "Pengguna" : profile.name());
        if (profile == null) return;
        ((Label) card.lookup(".user-role")).setText(profile.job() == null ? "Lihat profil" : profile.job());
        showPhoto((StackPane) card.lookup(".avatar"), profile.photo(), SIZE);
    }

    /** Menutup ikon avatar dengan foto bulat, atau menampilkan ikonnya lagi bila {@code photo} null. */
    static void showPhoto(StackPane avatar, byte[] photo, double size) {
        avatar.getChildren().removeIf(Circle.class::isInstance);
        if (photo == null) return;
        Image image = new Image(new ByteArrayInputStream(photo), 2 * size, 2 * size, true, true); // dua kali, untuk layar berskala
        if (!image.isError()) avatar.getChildren().add(new Circle(size / 2, new ImagePattern(image)));
    }
}
