package com.rplbo.ukdw.todolistfix.util;

import javafx.application.Platform;

import java.awt.Desktop;
import java.net.URI;
import java.util.function.Consumer;

/** Membuka alamat web di browser pengguna. */
public final class Browser {

    private static Consumer<String> replacement;

    private Browser() {}

    /** Hanya untuk pengujian; null mengembalikan browser asli. */
    public static void openWithForTests(Consumer<String> opener) { replacement = opener; }

    public static void open(String url) {
        if (replacement != null) {
            replacement.accept(url);
            return;
        }
        // Desktop.browse bisa lambat; jangan blok thread UI.
        Thread t = new Thread(() -> {
            try {
                Desktop.getDesktop().browse(URI.create(url));
            } catch (Exception | LinkageError e) {
                AppLog.error("Gagal membuka browser", e);
                Platform.runLater(() -> DialogUtil.showError("Browser tidak bisa dibuka", "Pastikan browser bawaan sudah diatur di Windows, lalu coba lagi."));
            }
        }, "open-browser");
        t.setDaemon(true);
        t.start();
    }
}
