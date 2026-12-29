package com.rplbo.ukdw.todolistfix.util;

import com.rplbo.ukdw.todolistfix.FakeGoogle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

/** Masuk dengan Google: browser ditiru, dan Google diganti server lokal. */
@Timeout(20)
class GoogleSignInTest {

    private FakeGoogle google;
    private GoogleSignIn signIn;

    @BeforeEach
    void setUp() throws Exception {
        google = new FakeGoogle();
        signIn = new GoogleSignIn("klien-uji", "kunci-uji");
    }

    @AfterEach
    void tearDown() throws Exception {
        signIn.close();
        google.close();
    }

    private static Map<String, String> parameters(String query) {
        Map<String, String> found = new HashMap<>();
        for (String pair : query.split("&")) found.put(pair.split("=")[0], URLDecoder.decode(pair.split("=", 2)[1], StandardCharsets.UTF_8));
        return found;
    }

    private static HttpResponse<String> visit(String url) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String failure(CompletableFuture<GmailAccount> result) {
        Throwable cause = assertThrows(CompletionException.class, result::join).getCause();
        assertInstanceOf(IllegalStateException.class, cause);
        return cause.getMessage();
    }

    @Test
    void onlyTheAnswerToThisRequestIsAccepted() throws Exception {
        Map<String, String> asked = parameters(URI.create(signIn.url()).getRawQuery());
        assertEquals("openid email https://www.googleapis.com/auth/gmail.send", asked.get("scope"), "tidak meminta izin membaca inbox");
        assertEquals("S256", asked.get("code_challenge_method"));
        String redirect = asked.get("redirect_uri");
        assertTrue(redirect.matches("http://127\\.0\\.0\\.1:\\d+"), redirect);

        CompletableFuture<GmailAccount> result = CompletableFuture.supplyAsync(signIn::await);
        try (Socket silent = new Socket("127.0.0.1", URI.create(redirect).getPort())) { // koneksi cadangan browser
            assertEquals(404, visit(redirect + "/favicon.ico").statusCode());
        }
        assertEquals(404, visit(redirect + "/?code=curian&state=salah").statusCode());
        assertFalse(result.isDone());
        assertEquals(0, google.requests("/token").size(), "kode dengan state yang salah tidak dipakai");

        HttpResponse<String> page = visit(redirect + "/?state=" + asked.get("state") + "&code=4%2Fkode-asli&scope=x");
        assertTrue(page.body().contains("Kembali ke Pinnacle Gig"));
        GmailAccount account = result.join();
        assertEquals(new GmailAccount("rina@gmail.com", "klien-uji", "kunci-uji", "izin-uji"), account);

        String request = google.requests("/token").get(0);
        Map<String, String> sent = parameters(request.substring(request.indexOf("\r\n\r\n") + 4));
        assertEquals("4/kode-asli", sent.get("code"));
        assertEquals(redirect, sent.get("redirect_uri"));
        assertEquals(asked.get("code_challenge"), Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(sent.get("code_verifier").getBytes(StandardCharsets.US_ASCII))));
    }

    @Test
    void withoutPermissionToSendNothingIsConnected() throws Exception {
        google.signedIn("openid https://www.googleapis.com/auth/userinfo.email");
        Map<String, String> asked = parameters(URI.create(signIn.url()).getRawQuery());
        CompletableFuture<GmailAccount> result = CompletableFuture.supplyAsync(signIn::await);
        visit(asked.get("redirect_uri") + "/?code=kode&state=" + asked.get("state"));
        assertTrue(failure(result).startsWith("Izin mengirim email belum diberikan"));
    }

    @Test
    void refusingAtGoogleIsExplained() throws Exception {
        Map<String, String> asked = parameters(URI.create(signIn.url()).getRawQuery());
        CompletableFuture<GmailAccount> result = CompletableFuture.supplyAsync(signIn::await);
        assertTrue(visit(asked.get("redirect_uri") + "/?error=access_denied&state=" + asked.get("state")).body().contains("Izin belum diberikan"));
        assertEquals("Izin tidak diberikan di halaman Google.", failure(result));
        assertEquals(0, google.requests("/token").size());
    }

    @Test
    void cancellingStopsWaiting() throws Exception {
        CompletableFuture<GmailAccount> result = CompletableFuture.supplyAsync(signIn::await);
        Thread.sleep(200);
        signIn.close();
        Throwable cause = assertThrows(Exception.class, result::join);
        assertTrue(cause instanceof CancellationException || cause.getCause() instanceof CancellationException, cause.toString());
    }
}
