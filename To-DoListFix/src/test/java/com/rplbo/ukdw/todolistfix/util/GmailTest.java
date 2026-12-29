package com.rplbo.ukdw.todolistfix.util;

import com.rplbo.ukdw.todolistfix.FakeGoogle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Email yang dikirim ke Gmail, dan penjelasan bila gagal. */
class GmailTest {

    private static final String SEND = "/gmail/v1/users/me/messages/send";
    private static final GmailAccount RINA = new GmailAccount("rina@gmail.com", "klien-uji", "kunci-uji", "izin-uji");
    private FakeGoogle google;

    @BeforeEach
    void setUp() throws Exception { google = new FakeGoogle(); }

    @AfterEach
    void tearDown() throws Exception { google.close(); }

    private static String failure() {
        return assertThrows(IllegalStateException.class, () -> Gmail.send(RINA, "klien@contoh.com", "Subjek", "Isi")).getMessage();
    }

    @Test
    void theEmailArrivesExactlyAsWritten() {
        String subject = "Penawaran desain logo & 5 konten feed untuk Kopi Senja – revisi kedua ☕, mohon dicek ya Mbak Rina";
        String body = "Halo Mbak Rina,\n\nHarganya Rp2.000.000 – sudah termasuk 2× revisi. 😊\nTerima kasih!";
        Gmail.send(RINA, "klien@contoh.com", subject, body);
        String email = google.emails().get(0);
        assertEquals(subject, FakeGoogle.subject(email));
        assertEquals(body, FakeGoogle.body(email));
        assertTrue(email.startsWith("From: rina@gmail.com\r\nTo: klien@contoh.com\r\nSubject: "), email);
        assertTrue(google.requests(SEND).get(0).toLowerCase().contains("authorization: bearer akses-uji"));
        assertTrue(google.requests("/token").get(0).contains("refresh_token=izin-uji"));
    }

    /** Teks dari klien bisa ikut ke subjek; itu tidak boleh menambah penerima. */
    @Test
    void textCannotAddRecipients() {
        Gmail.send(RINA, "klien@contoh.com", "Halo\r\nBcc: lain@contoh.com", "Isi\r\n\r\nBcc: lain@contoh.com");
        String headers = google.emails().get(0).split("\r\n\r\n")[0];
        assertEquals(List.of("From", "To", "Subject", "MIME-Version", "Content-Type", "Content-Transfer-Encoding"),
                headers.lines().map(l -> l.split(":")[0]).collect(Collectors.toList()));
        for (String bad : List.of("a@b.com, c@d.com", "a@b.com\r\nBcc: c@d.com", "a@b.com c@d.com", "Rina <a@b.com>", "a@b", "@b.com", "a@@b.com", "", "a@b.com\n")) {
            assertFalse(Gmail.isAddress(bad), bad);
            assertThrows(IllegalStateException.class, () -> Gmail.send(RINA, bad, "S", "I"), bad);
        }
        assertTrue(Gmail.isAddress("rina.k+proyek@kopi-senja.co.id"));
        assertEquals(1, google.emails().size());
    }

    @Test
    void failuresAreExplainedAndNeverRepeated() throws Exception {
        google.on(SEND, 403, "{\"error\":{\"errors\":[{\"reason\":\"accessNotConfigured\"}]}}");
        assertTrue(failure().startsWith("Gmail API belum diaktifkan"));
        google.on(SEND, 403, "{\"error\":{\"errors\":[{\"reason\":\"dailyLimitExceeded\"}]}}");
        assertTrue(failure().startsWith("Batas kirim Gmail"));
        google.on(SEND, 401, "{}");
        assertTrue(failure().startsWith("Izin Gmail sudah tidak berlaku"));
        google.on(SEND, 400, "{}");
        assertTrue(failure().contains("Periksa alamat penerimanya"));
        // Setelah permintaannya sampai, hasilnya tidak bisa dipastikan: jangan mengaku gagal, dan jangan mengulang.
        google.on(SEND, 503, "");
        assertTrue(failure().startsWith("Belum pasti terkirim"));
        google.on(SEND, 0, "");
        int before = google.requests(SEND).size();
        assertTrue(failure().startsWith("Belum pasti terkirim"));
        assertEquals(before + 1, google.requests(SEND).size(), "tidak pernah diulang sendiri");

        int sent = google.requests(SEND).size();
        google.on("/token", 400, "{\"error\":\"invalid_grant\"}");
        assertTrue(failure().startsWith("Izin Gmail sudah tidak berlaku"));
        google.on("/token", 401, "{\"error\":\"invalid_client\"}");
        assertTrue(failure().startsWith("Google tidak mengenali Client ID"));
        google.on("/token", 502, "<html>");
        assertTrue(failure().startsWith("Google belum bisa memproses"));
        google.on("/token", 0, "");
        assertTrue(failure().startsWith("Google tidak bisa dihubungi"));
        assertEquals(sent, google.requests(SEND).size(), "tanpa izin tidak ada yang dikirim");
    }

    @Test
    void secretsStayOutOfTextAndLogs() {
        assertEquals("GmailAccount[rina@gmail.com]", RINA.toString());
        google.on(SEND, 403, "{\"error\":\"klien@contoh.com ditolak\"}");
        Throwable failure = assertThrows(IllegalStateException.class, () -> Gmail.send(RINA, "klien@contoh.com", "Subjek", "Isi rahasia"));
        String log = AppLog.describe(failure);
        assertTrue(log.contains("Gmail menjawab 403"), log);
        for (String secret : List.of("izin-uji", "kunci-uji", "akses-uji", "Isi rahasia", "klien@contoh.com")) assertFalse(log.contains(secret), secret);
    }

    @Test
    void whatsAppLinksFollowTheOfficialFormat() {
        for (String typed : List.of("0812-3456-7890", "+62 812 3456 7890", "812 3456 7890", "(0812) 3456.7890", "0062 812 3456 7890", "+62 0812 3456 7890", "6281234567890")) {
            assertEquals("6281234567890", WhatsApp.number(typed), typed);
        }
        assertEquals("819012345678", WhatsApp.number("+81 90 1234 5678"));
        for (String bad : List.of("", "0812", "klien@contoh.com", "0812 abc 7890", "08123456789012345")) assertNull(WhatsApp.number(bad), bad);

        assertEquals("https://wa.me/6281234567890?text=Halo%20Mbak%2C%0A1%2B1%20%26%20%E2%98%95", WhatsApp.link("6281234567890", "Halo Mbak,\n1+1 & ☕"));
        assertEquals("https://wa.me/?text=Halo", WhatsApp.link(null, "Halo"));
        assertTrue(WhatsApp.fits(WhatsApp.link(null, "a".repeat(1000))));
        assertFalse(WhatsApp.fits(WhatsApp.link(null, "a".repeat(2000))));
    }
}
