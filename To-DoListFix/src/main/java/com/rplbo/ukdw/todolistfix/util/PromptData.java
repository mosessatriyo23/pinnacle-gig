package com.rplbo.ukdw.todolistfix.util;

/** Menandai teks dari pengguna atau klien sebagai data, supaya perintah di dalamnya tidak dibaca sebagai permintaan. */
public final class PromptData {

    private PromptData() {}

    /** Membungkus teks dengan tag. Tag yang sama di dalam teksnya dirusak, jadi isinya tidak bisa menutup bungkusnya. */
    public static String wrap(String tag, String text) {
        return "<" + tag + ">\n" + text.trim().replaceAll("(?i)<(?=\\s*/?\\s*" + tag + ")", "(") + "\n</" + tag + ">";
    }
}
