package com.rplbo.ukdw.todolistfix.util;

import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Window;

/**
 * Mode gelap (bawaan) atau terang. Warnanya ada di styles.css: ".root" untuk gelap dan ".root.light" untuk terang.
 * Pilihannya diingat di perangkat ini, jadi juga berlaku di halaman masuk.
 */
public final class Theme {

    private static final String KEY = "lightMode";
    private static final String STYLE_CLASS = "light";
    private static Boolean light;

    private Theme() {}

    private static final ChangeListener<Parent> ROOT_CHANGED = (o, was, root) -> apply(root);
    private static final ChangeListener<Scene> SCENE_CHANGED = (o, was, scene) -> follow(scene);

    /** Panggil sekali sebelum jendela pertama tampil. Dialog, menu, dan daftar pilihan juga jendela tersendiri. */
    public static void install() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window window : change.getAddedSubList()) {
                    window.sceneProperty().removeListener(SCENE_CHANGED); // jendela yang dibuka lagi tidak didaftarkan dua kali
                    window.sceneProperty().addListener(SCENE_CHANGED);
                    follow(window.getScene());
                }
            }
        });
    }

    private static void follow(Scene scene) {
        if (scene == null) return;
        scene.rootProperty().removeListener(ROOT_CHANGED);
        scene.rootProperty().addListener(ROOT_CHANGED);
        apply(scene.getRoot());
    }

    public static boolean isLight() {
        if (light == null) light = SessionHelper.prefs().getBoolean(KEY, false);
        return light;
    }

    /** Berganti mode dan mengingatnya. */
    public static void toggle() {
        use(!isLight());
        SessionHelper.prefs().putBoolean(KEY, light);
    }

    /** Berganti mode tanpa mengingatnya. Null membaca lagi pilihan yang tersimpan. */
    public static void use(Boolean lightMode) {
        light = lightMode;
        for (Window window : Window.getWindows()) {
            if (window.getScene() != null) apply(window.getScene().getRoot());
        }
    }

    public static void apply(Parent root) {
        if (root == null) return;
        root.getStyleClass().remove(STYLE_CLASS);
        if (isLight()) root.getStyleClass().add(STYLE_CLASS);
    }
}
