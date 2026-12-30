package com.rplbo.ukdw.todolistfix.util;

/** Menandai teks dari pengguna atau klien sebagai data, supaya perintah di dalamnya tidak dibaca sebagai permintaan. */
public final class PromptData {

    private PromptData() {}

    /**
     * Membungkus teks dengan tag. Semua tag aplikasi memakai garis bawah, dan tag seperti itu di dalam teksnya dirusak,
     * jadi isinya tidak bisa menutup bungkusnya atau menyamar sebagai bagian lain.
     */
    public static String wrap(String tag, String text) {
        return "<" + tag + ">\n" + text.trim().replaceAll("(?i)<(?=\\s*/?\\s*[a-z]+_[a-z])", "(") + "\n</" + tag + ">";
    }
}
