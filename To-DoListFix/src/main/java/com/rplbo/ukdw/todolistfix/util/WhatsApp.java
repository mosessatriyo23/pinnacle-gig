package com.rplbo.ukdw.todolistfix.util;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Tautan resmi "klik untuk chat" (faq.whatsapp.com/5913398998672934): WhatsApp terbuka dengan pesan yang sudah terisi,
 * dan pengguna sendiri yang menekan kirim. Aplikasi ini tidak pernah mengirim pesan WhatsApp.
 */
public final class WhatsApp {

    /** Alamat yang lebih panjang bisa terpotong saat Windows membuka browser. */
    private static final int MAX_LINK = 2000;

    private WhatsApp() {}

    /** Nomor dalam format internasional tanpa "+", misalnya 6281234567890; null bila tidak sah. Awalan 0 dianggap nomor Indonesia. */
    public static String number(String text) {
        String typed = text.replaceAll("[\\s().-]", "");
        boolean international = typed.startsWith("+") || typed.startsWith("00");
        String digits = typed.replaceFirst("^(\\+|00|0)", "");
        if (!international && (typed.startsWith("0") || typed.startsWith("8"))) digits = "62" + digits;
        digits = digits.replaceFirst("^620", "62"); // "+62 0812…" tetap dimengerti
        return digits.matches("[1-9]\\d{7,14}") ? digits : null;
    }

    /**
     * @param number dari {@link #number}, atau null supaya pengguna memilih kontaknya di WhatsApp
     * @param text   pesannya, atau null untuk chat kosong
     */
    public static String link(String number, String text) {
        if (number == null && text == null) return "https://web.whatsapp.com/";
        return "https://wa.me/" + (number == null ? "" : number)
                + (text == null ? "" : "?text=" + URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20"));
    }

    public static boolean fits(String link) { return link.length() <= MAX_LINK; }
}
