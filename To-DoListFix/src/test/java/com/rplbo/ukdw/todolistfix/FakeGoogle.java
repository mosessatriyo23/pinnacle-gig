package com.rplbo.ukdw.todolistfix;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Server lokal pengganti Google: masuk, kirim email, dan cabut izin. Tidak ada yang keluar dari komputer ini. */
public final class FakeGoogle implements Closeable {

    public static final String SCOPE = "openid https://www.googleapis.com/auth/userinfo.email https://www.googleapis.com/auth/gmail.send";

    private final Map<String, FakeProxy.Reply> replies = new ConcurrentHashMap<>();
    private final FakeProxy server = new FakeProxy(this::answer, "");

    public FakeGoogle() throws IOException {
        signedIn(SCOPE);
        on("/gmail/v1/users/me/messages/send", 200, "{\"id\":\"m1\"}");
        on("/revoke", 200, "{}");
        System.setProperty("pinnacle.google.url", server.url());
    }

    public void signedIn(String scope) {
        String id = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"email\":\"rina@gmail.com\"}".getBytes(StandardCharsets.UTF_8));
        on("/token", 200, "{\"access_token\":\"akses-uji\",\"refresh_token\":\"izin-uji\",\"scope\":\"" + scope + "\",\"id_token\":\"a." + id + ".c\"}");
    }

    /** @param status 0 untuk memutus koneksi tanpa menjawab */
    public void on(String path, int status, String body) { replies.put(path, new FakeProxy.Reply(status, body)); }

    private FakeProxy.Reply answer(String request) {
        return replies.getOrDefault(request.split(" ")[1], new FakeProxy.Reply(404, "{}"));
    }

    public List<String> requests(String path) { return server.requests.stream().filter(r -> r.startsWith("POST " + path + " ")).toList(); }

    /** Email yang diterima Gmail, sudah dibuka dari base64url. */
    public List<String> emails() {
        return requests("/gmail/v1/users/me/messages/send").stream().map(r -> {
            try {
                String raw = new ObjectMapper().readTree(r.substring(r.indexOf("\r\n\r\n") + 4)).path("raw").asText();
                return new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.US_ASCII);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }).toList();
    }

    /** Isi sebuah email, seperti yang dibaca penerimanya. */
    public static String body(String email) {
        return new String(Base64.getMimeDecoder().decode(email.substring(email.indexOf("\r\n\r\n") + 4)), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** Subjek sebuah email, seperti yang dibaca penerimanya. */
    public static String subject(String email) {
        StringBuilder text = new StringBuilder();
        String header = email.split("Subject: ")[1].split("\r\nMIME-Version")[0];
        for (String word : header.split("\r\n ")) {
            if (word.length() > 75 || !word.matches("=\\?UTF-8\\?B\\?[A-Za-z0-9+/=]*\\?=")) throw new AssertionError(word);
            text.append(new String(Base64.getDecoder().decode(word.substring(10, word.length() - 2)), StandardCharsets.UTF_8));
        }
        return text.toString();
    }

    @Override
    public void close() throws IOException {
        System.clearProperty("pinnacle.google.url");
        server.close();
    }
}
