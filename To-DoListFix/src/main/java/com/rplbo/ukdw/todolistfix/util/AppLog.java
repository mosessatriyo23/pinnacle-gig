package com.rplbo.ukdw.todolistfix.util;

import com.anthropic.errors.AnthropicServiceException;
import javafx.fxml.LoadException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.logging.FileHandler;
import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Catatan kesalahan aplikasi di file, supaya kegagalan pada aplikasi terinstal (tanpa konsol) bisa ditelusuri.
 * Jangan pernah mencatat isi brief, password, PIN, kode akses, atau API key.
 */
public final class AppLog {

    private static final int MAX_BYTES = 1_000_000;
    private static final int MAX_FILES = 5;
    private static final Logger LOG = Logger.getLogger("com.rplbo.ukdw.todolistfix");
    private static FileHandler file;
    private static Path folder;

    private AppLog() {}

    /** Mulai menulis ke folder ini. Bila foldernya tidak bisa ditulis, aplikasi tetap berjalan tanpa file log. */
    public static synchronized void init(Path dir) {
        close();
        try {
            Files.createDirectories(dir);
            String pattern = dir.toAbsolutePath().toString().replace("%", "%%") + "/pinnacle-%g.log";
            FileHandler handler = new FileHandler(pattern, MAX_BYTES, MAX_FILES, true);
            handler.setEncoding(StandardCharsets.UTF_8.name());
            handler.setFormatter(new Formatter() {
                @Override
                public String format(LogRecord r) {
                    return String.format("%1$tF %1$tT %2$s %3$s%n", r.getMillis(), r.getLevel().getName(), r.getMessage());
                }
            });
            LOG.addHandler(handler);
            file = handler;
            folder = dir;
        } catch (IOException | SecurityException e) {
            warn("File log tidak bisa dibuat di " + dir);
        }
    }

    public static synchronized void close() {
        if (file == null) return;
        LOG.removeHandler(file);
        file.close();
        file = null;
    }

    /** Baris "Catatan kesalahan: ..." untuk pesan ke pengguna; kosong bila file log tidak ada. */
    public static synchronized String locationHint() {
        return file == null ? "" : "\n\nCatatan kesalahan: " + folder.toAbsolutePath();
    }

    public static void info(String message) { LOG.log(Level.INFO, message); }

    public static void warn(String message) { LOG.log(Level.WARNING, message); }

    public static void error(String context, Throwable e) {
        LOG.log(Level.SEVERE, context + System.lineSeparator() + describe(e));
    }

    /**
     * Jenis kesalahan dan lokasinya di kode. Pesan hanya ditulis untuk jenis yang isinya diketahui aman;
     * pesan lain (termasuk semua kesalahan AI) bisa memuat isi brief atau data klien.
     */
    static String describe(Throwable error) {
        boolean ai = false;
        for (Throwable t = error; t != null; t = t.getCause()) {
            ai |= t instanceof AiException || t.getClass().getName().startsWith("com.anthropic.");
        }
        StringBuilder sb = new StringBuilder();
        for (Throwable t = error; t != null; t = t.getCause()) {
            sb.append(t == error ? "" : "Caused by: ").append(t.getClass().getName());
            if (t instanceof AnthropicServiceException api) sb.append(" (kode ").append(api.statusCode()).append(')');
            if (!ai && hasSafeMessage(t)) sb.append(": ").append(t.getMessage());
            for (StackTraceElement line : t.getStackTrace()) {
                sb.append(System.lineSeparator()).append("    at ").append(line);
            }
            sb.append(System.lineSeparator());
        }
        return sb.toString().stripTrailing();
    }

    private static boolean hasSafeMessage(Throwable t) {
        return t instanceof SQLException || t instanceof LoadException || t instanceof NullPointerException
                || t instanceof ClassCastException || t instanceof IndexOutOfBoundsException || t instanceof LinkageError
                || t instanceof IOException && !t.getClass().getName().startsWith("com.fasterxml.");
    }
}
