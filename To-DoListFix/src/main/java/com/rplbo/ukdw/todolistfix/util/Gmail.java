package com.rplbo.ukdw.todolistfix.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Mengirim email lewat Gmail milik pengguna. Izin yang diminta hanya untuk mengirim, jadi inbox tidak bisa dibaca.
 * Setiap kegagalan berupa IllegalStateException yang pesannya ditulis untuk pengguna.
 */
public final class Gmail {

    static final String SEND_SCOPE = "https://www.googleapis.com/auth/gmail.send";
    /** Pengganti alamat Google, hanya untuk pengujian. */
    static final String URL_PROPERTY = "pinnacle.google.url";

    private static final ObjectMapper JSON = new ObjectMapper();
    /** Satu alamat saja: tanpa spasi, koma, atau baris baru, sehingga tidak bisa menyelipkan penerima atau header lain. */
    private static final Pattern ADDRESS = Pattern.compile("[A-Za-z0-9._%+'-]{1,64}@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+");
    private static final int MAX_ADDRESS = 254;
    /** Satu "encoded-word" di header paling panjang 75 karakter, termasuk pembungkusnya. */
    private static final int MAX_WORD_BYTES = 45;

    private static final String OFFLINE = "Google tidak bisa dihubungi. Periksa koneksi internetmu, lalu coba lagi.";
    private static final String EXPIRED = "Izin Gmail sudah tidak berlaku. Hubungkan lagi di Pengaturan, tab Email.";
    private static final String UNSURE = "Belum pasti terkirim, karena Gmail tidak memberi jawaban. "
            + "Periksa folder Terkirim di Gmail sebelum mengirim lagi.";

    private Gmail() {}

    public static boolean isAddress(String text) {
        return text != null && text.length() <= MAX_ADDRESS && ADDRESS.matcher(text).matches();
    }

    /** Mengirim satu email teks. Tidak pernah diulang otomatis, supaya klien tidak menerima dua kali. */
    public static void send(GmailAccount from, String to, String subject, String body) {
        if (!isAddress(to)) throw new IllegalStateException("Email penerima tidak sah.");
        String token = token(Map.of("client_id", from.clientId(), "client_secret", from.clientSecret(),
                "refresh_token", from.refreshToken(), "grant_type", "refresh_token"), EXPIRED).path("access_token").asText();
        String raw = Base64.getUrlEncoder().encodeToString(message(from.email(), to, subject, body).getBytes(StandardCharsets.US_ASCII));
        HttpRequest request = HttpRequest.newBuilder(address("https://gmail.googleapis.com", "/gmail/v1/users/me/messages/send"))
                .timeout(Duration.ofSeconds(30)).header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"raw\":\"" + raw + "\"}")).build();
        HttpResponse<String> answer;
        try {
            answer = exchange(request);
        } catch (ConnectException | HttpConnectTimeoutException e) {
            throw new IllegalStateException(OFFLINE, e);
        } catch (IOException e) {
            throw new IllegalStateException(UNSURE, e); // permintaannya mungkin sudah sampai
        }
        if (answer.statusCode() / 100 != 2) throw refused(answer);
    }

    private static IllegalStateException refused(HttpResponse<String> answer) {
        int status = answer.statusCode();
        String body = answer.body();
        String reason;
        if (status >= 500) reason = UNSURE;
        else if (body.contains("accessNotConfigured") || body.contains("SERVICE_DISABLED")) {
            reason = "Gmail API belum diaktifkan di Google Cloud. Buka Pengaturan, tab Email, pilih Ubah koneksi, lalu Aktifkan Gmail API.";
        } else if (status == 401 || body.contains("insufficientPermissions") || body.contains("ACCESS_TOKEN_SCOPE_INSUFFICIENT")) reason = EXPIRED;
        else if (status == 429 || body.contains("imitExceeded")) reason = "Batas kirim Gmail sedang tercapai. Coba lagi beberapa jam lagi.";
        else if (status == 400) reason = "Gmail menolak email ini. Periksa alamat penerimanya.";
        else reason = "Gmail menolak email ini (kode " + status + ").";
        return new IllegalStateException(reason, new IOException("Gmail menjawab " + status));
    }

    /**
     * Meminta token ke Google.
     *
     * @param invalidGrant pesan bila izinnya tidak berlaku
     */
    static JsonNode token(Map<String, String> form, String invalidGrant) {
        HttpResponse<String> answer;
        try {
            answer = exchange(post("/token", form));
        } catch (IOException e) {
            throw new IllegalStateException(OFFLINE, e);
        }
        JsonNode json;
        try {
            json = JSON.readTree(answer.body());
        } catch (JsonProcessingException e) {
            json = JSON.createObjectNode();
        }
        if (answer.statusCode() == 200 && json.hasNonNull("access_token")) return json;
        String error = json.path("error").asText();
        throw new IllegalStateException(switch (error) {
            case "invalid_grant" -> invalidGrant;
            case "invalid_client", "unauthorized_client", "deleted_client" ->
                    "Google tidak mengenali Client ID atau Client secret ini. Periksa lagi, atau buat kunci baru.";
            default -> "Google belum bisa memproses permintaan ini (kode " + answer.statusCode() + "). Coba lagi nanti.";
        }, new IOException("Google menjawab " + answer.statusCode()));
    }

    /** Mencabut izin di sisi Google. @return false bila Google tidak bisa dihubungi atau menolak. */
    public static boolean revoke(GmailAccount account) {
        try {
            HttpResponse<String> answer = exchange(post("/revoke", Map.of("token", account.refreshToken())));
            return answer.statusCode() == 200 || answer.body().contains("invalid_token"); // sudah dicabut sebelumnya
        } catch (IOException e) {
            AppLog.error("Izin Gmail belum dicabut di Google", e);
            return false;
        }
    }

    private static HttpRequest post(String path, Map<String, String> form) {
        return HttpRequest.newBuilder(address("https://oauth2.googleapis.com", path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(encode(form))).build();
    }

    /** Koneksi baru setiap kali: koneksi lama yang sudah ditutup Google akan terlihat seperti kegagalan yang tidak pasti. */
    private static HttpResponse<String> exchange(HttpRequest request) throws IOException {
        try {
            return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()
                    .send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Dihentikan", e);
        }
    }

    static URI address(String host, String path) {
        String replacement = System.getProperty(URL_PROPERTY);
        return URI.create((replacement != null ? replacement : host) + path);
    }

    static String encode(Map<String, String> values) {
        return values.entrySet().stream().map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    /** Email teks polos. Subjek dan isinya dikodekan, jadi apa pun yang diketik tidak bisa menambah header. */
    static String message(String from, String to, String subject, String body) {
        String text = body.replace("\r\n", "\n").replace("\n", "\r\n");
        return "From: " + from + "\r\nTo: " + to + "\r\nSubject: " + header(subject) + "\r\nMIME-Version: 1.0\r\n"
                + "Content-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n"
                + Base64.getMimeEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8)) + "\r\n";
    }

    private static String header(String text) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        for (int c : text.replaceAll("\\s+", " ").strip().codePoints().toArray()) {
            String next = Character.toString(c);
            if (bytes(word.toString() + next).length > MAX_WORD_BYTES) {
                words.add(word.toString());
                word.setLength(0);
            }
            word.append(next);
        }
        words.add(word.toString());
        return words.stream().map(w -> "=?UTF-8?B?" + Base64.getEncoder().encodeToString(bytes(w)) + "?=").collect(Collectors.joining("\r\n "));
    }

    private static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }
}
