package com.rplbo.ukdw.todolistfix.util;

import com.rplbo.ukdw.todolistfix.FakeProxy;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/** Pengaturan AI tersimpan utuh, langsung dipakai, dan kode aksesnya tidak bocor. Semua lewat server tiruan. */
class AiSettingsTest {

    private static final String SECRET = "pg-rahasia-123";

    @TempDir
    Path dir;
    private Path file;

    @BeforeEach
    void setUp() {
        Assumptions.assumeFalse(ClaudeClientFactory.proxySetByEnvironment(), "PINNACLE_* di environment menang atas file");
        file = dir.resolve("config.properties");
        System.setProperty("pinnacle.config", file.toString());
        AiService.useTransportForTests(null);
        AiService.reconnect();
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("pinnacle.config");
        AiService.reconnect();
        AppLog.close();
    }

    private Properties saved() throws Exception {
        Properties p = new Properties();
        try (var in = Files.newInputStream(file)) { p.load(in); }
        return p;
    }

    @Test
    void savingKeepsTheOtherKeys() throws Exception {
        Files.writeString(file, "model=claude-opus-5-5\napi.base_url=https://lama.example\ncatatan=jangan hilang\n");
        ClaudeClientFactory.saveProxy("https://baru.example", SECRET);
        assertEquals(Map.of("model", "claude-opus-5-5", "catatan", "jangan hilang",
                "api.base_url", "https://baru.example", "access_code", SECRET), saved());
        assertEquals("https://baru.example", ClaudeClientFactory.baseUrl());
        assertTrue(ClaudeClientFactory.isActive());

        ClaudeClientFactory.saveProxy(null, null);
        assertEquals(Map.of("model", "claude-opus-5-5", "catatan", "jangan hilang"), saved());
        try (var files = Files.list(dir)) {
            assertEquals(1, files.count(), "file sementara tidak boleh tertinggal");
        }
    }

    @Test
    void theFolderIsCreatedForNewUsers() throws Exception {
        System.setProperty("pinnacle.config", dir.resolve("baru/config.properties").toString());
        assertNull(ClaudeClientFactory.baseUrl());
        ClaudeClientFactory.saveProxy("https://proxy.example", SECRET);
        assertEquals(SECRET, ClaudeClientFactory.accessCode());
    }

    @Test
    void newSettingsAreUsedWithoutRestarting() throws Exception {
        try (FakeProxy first = FakeProxy.answering("dari pertama"); FakeProxy second = FakeProxy.answering("dari kedua")) {
            ClaudeClientFactory.saveProxy(first.url(), SECRET);
            assertEquals("dari pertama", AiService.suggestTask("Logo", ""));
            ClaudeClientFactory.saveProxy(second.url(), "kode-baru");
            AiService.reconnect();
            assertEquals("dari kedua", AiService.suggestTask("Logo", ""));
            assertTrue(second.requests.get(0).contains("kode-baru"));
        }
    }

    @Test
    void connectionTestSendsOneTinyRequest() throws Exception {
        try (FakeProxy proxy = FakeProxy.answering("ok")) {
            AiService.testConnection(proxy.url(), SECRET);
            assertEquals(1, proxy.requests.size());
            String request = proxy.requests.get(0);
            assertTrue(request.startsWith("POST /v1/messages"), "jalur yang sama dengan permintaan lain");
            assertTrue(request.contains(SECRET));
            assertTrue(request.matches("(?s).*\"max_tokens\":\\s*16\\b.*"), "tes harus hemat kuota");
        }
    }

    @Test
    void failuresAreExplainedWithoutTheAccessCode() throws Exception {
        AppLog.init(dir.resolve("logs"));
        Map<FakeProxy, String> cases = Map.of(
                FakeProxy.failing(401, "authentication_error"), "Kode akses AI ditolak.",
                FakeProxy.failing(404, "not_found_error"), "Alamat proxy tidak dikenali",
                FakeProxy.failing(429, "rate_limit_error"), "Terlalu banyak permintaan",
                FakeProxy.failing(500, "api_error"), "Layanan AI sedang bermasalah (kode 500)",
                new FakeProxy(200, "<html>Selamat datang</html>"), "Alamat proxy tidak dikenali",
                new FakeProxy(200, "{\"ok\":true}"), "Alamat proxy tidak dikenali");
        for (var c : cases.entrySet()) {
            try (FakeProxy proxy = c.getKey()) {
                String message = message(proxy.url());
                assertTrue(message.startsWith(c.getValue()), message);
                assertEquals(1, proxy.requests.size(), "tes koneksi tidak mencoba ulang");
            }
        }
        FakeProxy closed = FakeProxy.answering("ok");
        closed.close();
        assertTrue(message(closed.url()).startsWith("Tidak bisa terhubung ke AI."), message(closed.url()));

        AppLog.close();
        String log = Files.readString(dir.resolve("logs/pinnacle-0.log"));
        assertTrue(log.contains("Tes koneksi AI gagal") && log.contains("kode 401"));
        assertFalse(log.contains(SECRET), "kode akses tidak boleh masuk log");
        assertFalse(log.contains("rincian teknis"));
    }

    private static String message(String url) {
        String message = assertThrows(AiException.class, () -> AiService.testConnection(url, SECRET)).getMessage();
        assertFalse(message.contains(SECRET), message);
        assertFalse(message.contains("rincian teknis"), message);
        return message;
    }

    @Test
    void addressesAreCleanedUpOrExplained() {
        assertEquals("https://proxy.workers.dev", ClaudeClientFactory.normalizeBaseUrl(" proxy.workers.dev/ "));
        assertEquals("http://localhost:8787", ClaudeClientFactory.normalizeBaseUrl("http://localhost:8787"));
        for (String wrong : new String[]{"http://proxy.workers.dev", "ftp://proxy.dev", "bukan alamat", "https://", "https://a.dev/?kode=1"}) {
            assertThrows(IllegalArgumentException.class, () -> ClaudeClientFactory.normalizeBaseUrl(wrong), wrong);
        }
    }

    @Test
    void withoutSettingsTheMessagePointsToTheDialog() {
        Assumptions.assumeFalse(ClaudeClientFactory.isActive(), "ada API key di environment");
        String message = assertThrows(AiException.class, () -> AiService.suggestTask("Logo", "")).getMessage();
        assertEquals("AI belum aktif. Buka Agen AI, lalu klik Pengaturan AI untuk menghubungkannya.", message);
    }

    @Test
    void longLimitsSayWhenToTryAgain() throws Exception {
        for (Map.Entry<String, String> c : Map.of("600", "10 menit", "18000", "5 jam", "20", "Tunggu sebentar", "besok", "Tunggu sebentar").entrySet()) {
            try (FakeProxy proxy = new FakeProxy(429, "{\"type\":\"error\",\"error\":{\"type\":\"rate_limit_error\",\"message\":\"rincian teknis\"}}",
                    "Retry-After: " + c.getKey() + "\r\nX-Should-Retry: false\r\n")) {
                ClaudeClientFactory.saveProxy(proxy.url(), "kode");
                AiService.reconnect();
                String message = assertThrows(AiException.class, () -> AiService.suggestTask("Logo", "")).getMessage();
                assertTrue(message.contains(c.getValue()), message);
                assertEquals(1, proxy.requests.size(), "batas dari proxy tidak dicoba ulang otomatis");
            }
        }
    }
}
