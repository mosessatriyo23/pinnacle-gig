package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.Browser;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import com.rplbo.ukdw.todolistfix.util.WhatsApp;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import java.sql.SQLException;
import java.util.Map;

/** Pesan untuk klien, baik usulan agen maupun yang ditulis sendiri di halaman proyek. */
final class ClientMessage {

    private ClientMessage() {}

    static GmailAccount gmail() {
        try {
            return GmailAccount.find(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca akun Gmail", e);
            return null;
        }
    }

    /** Apa yang terjadi dengan email ke alamat ini setelah disetujui dengan PIN. */
    static String sending(GmailAccount gmail) {
        return gmail == null ? "Belum bisa dikirim, karena Gmail belum terhubung."
                : "Setelah PIN dimasukkan, langsung terkirim dari " + gmail.email() + " dan tidak bisa ditarik.";
    }

    /** Membuka pesan ini di WhatsApp; pengguna yang menekan kirim di sana. */
    static void openWhatsApp(Map<String, Object> input) {
        String number = PinnacleTools.whatsApp(input);
        String message = String.valueOf(input.get("body"));
        String link = WhatsApp.link(number, message);
        if (!WhatsApp.fits(link)) {
            ClipboardContent content = new ClipboardContent();
            content.putString(message);
            Clipboard.getSystemClipboard().setContent(content);
            DialogUtil.showSuccess("Pesan disalin", "Pesannya terlalu panjang untuk diisi otomatis. Setelah WhatsApp terbuka, tempel di chat dengan Ctrl+V.");
            link = WhatsApp.link(number, null);
        }
        Browser.open(link);
    }
}
