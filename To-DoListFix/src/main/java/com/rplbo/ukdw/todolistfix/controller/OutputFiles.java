package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import javafx.application.Platform;

import java.awt.Desktop;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Penawaran dan salinan email yang disimpan aplikasi di folder output. */
final class OutputFiles {

    private OutputFiles() {}

    /**
     * File yang disebut di hasil sebuah aksi, bila masih ada. Alamatnya berasal dari teks di database, jadi hanya
     * dokumen yang benar-benar berada di folder output aplikasi yang diterima.
     */
    static Path find(String result) {
        int idx = result == null ? -1 : result.indexOf(": ");
        if (idx < 0) return null;
        try {
            // toRealPath menguraikan ".." dan symlink sebelum foldernya dibandingkan.
            Path file = Path.of(result.substring(idx + 2).trim()).toRealPath();
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            boolean document = name.endsWith(".html") || name.endsWith(".txt");
            boolean ours = file.startsWith(AgentSession.executor().outputDir().toRealPath());
            return document && ours && Files.isRegularFile(file) ? file : null;
        } catch (Exception ex) {
            return null;
        }
    }

    /** @return false bila filenya sudah tidak ada; pengguna sudah diberi tahu. */
    static boolean open(String result) {
        Path file = find(result);
        if (file == null) {
            DialogUtil.showWarning("File tidak ditemukan", "File ini sudah dipindahkan, diganti, atau dihapus.");
            return false;
        }
        if (!Desktop.isDesktopSupported()) {
            DialogUtil.showWarning("File tidak bisa dibuka dari sini", "Buka lewat File Explorer: " + file);
            return true;
        }
        // Desktop.open bisa lambat; jangan blok thread UI.
        Thread t = new Thread(() -> {
            try {
                Desktop.getDesktop().open(file.toFile());
            } catch (Exception ex) {
                AppLog.error("Gagal membuka file hasil", ex);
                Platform.runLater(() -> DialogUtil.showError("File tidak bisa dibuka", "Buka lewat File Explorer: " + file));
            }
        }, "open-file");
        t.setDaemon(true);
        t.start();
        return true;
    }
}
