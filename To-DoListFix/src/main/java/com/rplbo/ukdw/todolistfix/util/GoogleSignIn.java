package com.rplbo.ukdw.todolistfix.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;

/**
 * Masuk dengan Google di browser pengguna, sesuai panduan Google untuk aplikasi desktop: password hanya diketik di
 * halaman Google, lalu browser mengantar kode sekali pakai ke alamat lokal yang dibuka kelas ini. PKCE dan
 * {@code state} memastikan kode itu benar untuk permintaan ini.
 */
public final class GoogleSignIn implements Closeable {

    private static final Duration LIMIT = Duration.ofMinutes(5);
    private static final int MAX_REQUEST = 16_384;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ServerSocket server = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"));
    private final String state = random();
    private final String verifier = random();
    private final String clientId;
    private final String clientSecret;

    public GoogleSignIn(String clientId, String clientSecret) throws IOException {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /** Halaman masuk Google yang harus dibuka di browser. */
    public String url() {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("client_id", clientId);
        query.put("redirect_uri", redirect());
        query.put("response_type", "code");
        query.put("scope", "openid email " + Gmail.SEND_SCOPE);
        query.put("code_challenge", challenge());
        query.put("code_challenge_method", "S256");
        query.put("state", state);
        return Gmail.address("https://accounts.google.com", "/o/oauth2/v2/auth") + "?" + Gmail.encode(query);
    }

    /**
     * Menunggu pengguna selesai di browser. Jangan panggil dari thread UI.
     *
     * @throws IllegalStateException dengan pesan untuk pengguna bila gagal
     * @throws CancellationException bila {@link #close()} dipanggil sebelum selesai
     */
    public GmailAccount await() {
        JsonNode answer = Gmail.token(Map.of("client_id", clientId, "client_secret", clientSecret, "code", code(),
                "code_verifier", verifier, "redirect_uri", redirect(), "grant_type", "authorization_code"),
                "Masuk ke Google tidak selesai. Coba lagi.");
        // Di halaman Google pengguna bisa menghapus centang izin satu per satu.
        if (!Arrays.asList(answer.path("scope").asText().split(" ")).contains(Gmail.SEND_SCOPE)) {
            throw new IllegalStateException("Izin mengirim email belum diberikan. Coba lagi, dan centang izin itu di halaman Google.");
        }
        String email = email(answer.path("id_token").asText());
        String refreshToken = answer.path("refresh_token").asText();
        if (!Gmail.isAddress(email) || refreshToken.isEmpty()) {
            throw new IllegalStateException("Jawaban Google tidak lengkap. Coba lagi.");
        }
        return new GmailAccount(email, clientId, clientSecret, refreshToken);
    }

    private String code() {
        long deadline = System.nanoTime() + LIMIT.toNanos();
        while (true) {
            long left = Duration.ofNanos(deadline - System.nanoTime()).toMillis();
            if (left <= 0) throw new IllegalStateException("Waktu masuk habis. Coba lagi.");
            try {
                server.setSoTimeout((int) left);
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000); // browser kadang membuka koneksi cadangan tanpa mengirim apa pun
                    Map<String, String> query = query(socket.getInputStream());
                    if (!state.equals(query.get("state"))) {
                        reply(socket, "404 Not Found", "Halaman ini tidak dikenal.");
                        continue;
                    }
                    String code = query.get("code");
                    reply(socket, "200 OK", code != null ? "Selesai di sini. Kembali ke Pinnacle Gig."
                            : "Izin belum diberikan. Kembali ke Pinnacle Gig untuk mencoba lagi.");
                    if (code == null) throw new IllegalStateException("Izin tidak diberikan di halaman Google.");
                    return code;
                }
            } catch (SocketTimeoutException e) {
                // koneksi tanpa isi, atau waktunya habis: diperiksa di awal putaran berikutnya
            } catch (IOException e) {
                if (server.isClosed()) throw new CancellationException();
            }
        }
    }

    /** Isi setelah "?" di baris pertama permintaan browser. */
    private static Map<String, String> query(InputStream in) throws IOException {
        StringBuilder request = new StringBuilder();
        while (request.length() < MAX_REQUEST && request.indexOf("\r\n\r\n") < 0) {
            int c = in.read();
            if (c < 0) break;
            request.append((char) c);
        }
        Map<String, String> values = new HashMap<>();
        String[] line = request.toString().split("\r\n", 2)[0].split(" ");
        if (line.length < 2 || !line[0].equals("GET") || !line[1].startsWith("/?")) return values;
        for (String pair : line[1].substring(2).split("&")) {
            int equals = pair.indexOf('=');
            if (equals > 0) values.put(pair.substring(0, equals), decode(pair.substring(equals + 1)));
        }
        return values;
    }

    private static String decode(String text) {
        try {
            return URLDecoder.decode(text, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static void reply(Socket socket, String status, String text) {
        byte[] page = ("<!doctype html><html lang=\"id\"><meta charset=\"utf-8\"><title>Pinnacle Gig</title>"
                + "<body style=\"font:18px 'Segoe UI',sans-serif;margin:15vh auto;text-align:center;color:#1e1b4b\">" + text)
                .getBytes(StandardCharsets.UTF_8);
        try {
            socket.getOutputStream().write(("HTTP/1.1 " + status + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + page.length
                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().write(page);
            socket.getOutputStream().flush();
        } catch (IOException e) {
            // tabnya sudah ditutup; kodenya tetap bisa dipakai
        }
    }

    /** Alamat email dari ID token. Tanda tangannya tidak perlu diperiksa, karena token datang langsung dari Google lewat HTTPS. */
    private static String email(String idToken) {
        try {
            return new ObjectMapper().readTree(Base64.getUrlDecoder().decode(idToken.split("\\.")[1])).path("email").asText();
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    private String redirect() { return "http://127.0.0.1:" + server.getLocalPort(); }

    private String challenge() {
        try {
            return base64(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e); // selalu ada di Java
        }
    }

    private static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return base64(bytes);
    }

    private static String base64(byte[] bytes) { return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }

    /** Berhenti menunggu. Aman dipanggil lebih dari sekali. */
    @Override
    public void close() {
        try {
            server.close();
        } catch (IOException e) {
            // tidak ada yang perlu dilakukan
        }
    }
}
