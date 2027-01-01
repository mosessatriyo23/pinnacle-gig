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
        System.clearProperty("anthropic.baseUrl");
        System.clearProperty("pinnacle.builtin");
        AiService.reconnect();
        AppLog.close();
    }

    /** Seperti di paket rilis: alamat proxy dan kode akses juri ada di file di sebelah jar. */
    private void builtIn(String content) throws Exception {
        Path builtIn = dir.resolve("koneksi-bawaan.properties");
        Files.writeString(builtIn, content);
        System.setProperty("pinnacle.builtin", builtIn.toString());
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
    void onlyTheChosenWayToConnectIsKept() throws Exception {
        Files.writeString(file, "model=claude-opus-5-5\n");
        ClaudeClientFactory.saveProxy("https://proxy.example", "kode");
        ClaudeClientFactory.saveApiKey(SECRET);
        assertEquals(Map.of("model", "claude-opus-5-5", "api_key", SECRET), saved(), "kode akses yang tidak dipakai lagi dihapus");
        assertFalse(ClaudeClientFactory.usesProxy());
        assertEquals(SECRET, ClaudeClientFactory.apiKey());
        ClaudeClientFactory.saveProxy("https://proxy.example", "kode");
        assertEquals(Map.of("model", "claude-opus-5-5", "api.base_url", "https://proxy.example", "access_code", "kode"), saved());
        ClaudeClientFactory.saveApiKey(null);
        assertEquals(Map.of("model", "claude-opus-5-5"), saved());
    }

    /** N-26: API key dari dialog dipakai semua fitur AI, tanpa environment variable. */
    @Test
    void theSavedApiKeyIsUsed() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.keySetByEnvironment(), "ANTHROPIC_* di environment menang atas file");
        try (FakeProxy anthropic = FakeProxy.answering("dari Claude tiruan")) {
            System.setProperty("anthropic.baseUrl", anthropic.url());
            assertFalse(ClaudeClientFactory.isActive());
            ClaudeClientFactory.saveApiKey(SECRET);
            AiService.reconnect();
            assertTrue(ClaudeClientFactory.isActive());
            assertEquals("dari Claude tiruan", AiService.suggestTask("Logo", ""));
            AiService.testConnection(null, SECRET);
            assertEquals(2, anthropic.requests.size());
            for (String request : anthropic.requests) assertTrue(request.contains("Bearer " + SECRET), "key dikirim di header");
        }
    }

    @Test
    void theReleaseWorksWithoutAnySettings() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.keySetByEnvironment(), "ANTHROPIC_* di environment menang atas koneksi bawaan");
        try (FakeProxy jury = FakeProxy.answering("dari proxy juri")) {
            builtIn("api.base_url=" + jury.url() + "\naccess_code=" + SECRET + "\n");
            assertTrue(ClaudeClientFactory.isActive());
            assertTrue(ClaudeClientFactory.usesBuiltIn());
            assertEquals("dari proxy juri", AiService.suggestTask("Logo", ""));
            assertTrue(jury.requests.get(0).contains("Bearer " + SECRET));
            assertFalse(Files.exists(file), "kode bawaan tidak disalin ke pengaturan pengguna");
        }
    }

    @Test
    void theUsersOwnConnectionReplacesTheBuiltInOne() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.keySetByEnvironment(), "ANTHROPIC_* di environment menang atas koneksi bawaan");
        builtIn("api.base_url=https://juri.example\naccess_code=kode-juri\n");
        ClaudeClientFactory.saveApiKey(SECRET);
        assertFalse(ClaudeClientFactory.usesProxy(), "API key pengguna tidak boleh kalah dari koneksi bawaan");
        assertNull(ClaudeClientFactory.accessCode());
        ClaudeClientFactory.saveProxy("https://proxy.example", "kode-sendiri");
        assertEquals("https://proxy.example", ClaudeClientFactory.baseUrl());
        assertEquals("kode-sendiri", ClaudeClientFactory.accessCode());
        Files.writeString(file, "api.base_url=https://proxy.example\n");
        assertFalse(ClaudeClientFactory.isActive(), "kode bawaan tidak boleh terkirim ke alamat milik pengguna");
        assertNull(ClaudeClientFactory.accessCode());
        ClaudeClientFactory.saveProxy(null, null);
        assertEquals("https://juri.example", ClaudeClientFactory.baseUrl(), "mengosongkan pengaturan kembali ke koneksi bawaan");
    }

    @Test
    void aMissingOrIncompleteBuiltInConnectionIsIgnored() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.keySetByEnvironment(), "ada API key di environment");
        System.setProperty("pinnacle.builtin", dir.resolve("tidak-ada.properties").toString());
        assertEquals(ClaudeClientFactory.NOT_SET, ClaudeClientFactory.problem());
        builtIn("api.base_url=https://juri.example\n");
        assertEquals(ClaudeClientFactory.NOT_SET, ClaudeClientFactory.problem());
    }

    /** Pengguna tidak bisa memperbaiki kode bawaan, jadi langkah berikutnya bukan memeriksa kodenya. */
    @Test
    void aRevokedBuiltInCodeIsExplained() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.keySetByEnvironment(), "ANTHROPIC_* di environment menang atas koneksi bawaan");
        try (FakeProxy jury = FakeProxy.failing(401, "authentication_error")) {
            builtIn("api.base_url=" + jury.url() + "\naccess_code=" + SECRET + "\n");
            String revoked = "Koneksi AI bawaan sudah tidak berlaku. Hubungkan AI dengan API key Anthropic milikmu di Pengaturan AI.";
            assertEquals(revoked, assertThrows(AiException.class, () -> AiService.suggestTask("Logo", "")).getMessage());
            assertEquals(revoked, assertThrows(AiException.class, () -> AiService.testConnection(jury.url(), SECRET)).getMessage());
            assertEquals("Kode akses AI ditolak. Periksa lagi kodenya di Pengaturan AI.",
                    assertThrows(AiException.class, () -> AiService.testConnection(jury.url(), "kode-ketikan")).getMessage());
        }
    }

    /** Semua pengguna paket rilis berbagi satu jatah harian. */
    @Test
    void theSharedDailyLimitOffersAnotherWay() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.keySetByEnvironment(), "ANTHROPIC_* di environment menang atas koneksi bawaan");
        try (FakeProxy jury = new FakeProxy(429, "{\"type\":\"error\",\"error\":{\"type\":\"rate_limit_error\",\"message\":\"x\"}}", "Retry-After: 18000\r\n")) {
            builtIn("api.base_url=" + jury.url() + "\naccess_code=" + SECRET + "\n");
            assertEquals("Batas pemakaian AI sudah tercapai. Coba lagi dalam 5 jam, atau pakai API key Anthropic milikmu di Pengaturan AI.",
                    assertThrows(AiException.class, () -> AiService.testConnection(jury.url(), SECRET)).getMessage());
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

    /** N-25: langkah perbaikan yang disebut harus benar, untuk API key sendiri maupun proxy. */
    @Test
    void failuresPointToWhatTheUserCanFix() throws Exception {
        String credit = "Your credit balance is too low to access the Anthropic API. Please go to Plans & Billing to upgrade or purchase credits.";
        String limit = "You have reached your specified API usage limits. You will regain access on 2027-02-01 at 00:00 UTC.";
        String cap = "x\",\"details\":{\"error_code\":\"enforced_spend_limit_reached\"},\"y\":\"";
        String noCreditDirect = "Kredit atau batas belanja API key ini sudah habis. Periksa bagian Billing di platform.claude.com.";
        String noCreditProxy = "Kredit AI milik pengelola proxy sudah habis. Hubungi pengelola proxy.";
        // {kode, jenis, isi pesan API, pesan dengan API key, pesan dengan proxy}
        Object[][] cases = {
                {400, "invalid_request_error", credit, noCreditDirect, noCreditProxy},
                {400, "invalid_request_error", limit, noCreditDirect, noCreditProxy},
                {402, "billing_error", "x", noCreditDirect, noCreditProxy},
                {429, "rate_limit_error", cap, noCreditDirect, noCreditProxy},
                {401, "authentication_error", "x", "API key ditolak. Periksa lagi key-nya di Pengaturan AI.",
                        "Kode akses AI ditolak. Periksa lagi kodenya di Pengaturan AI."},
                {403, "permission_error", "x", "API key ini tidak punya izin memakai layanan AI. Periksa aksesnya di platform.claude.com.",
                        "Kode akses AI ditolak. Periksa lagi kodenya di Pengaturan AI."},
                {404, "not_found_error", "model: claude-opus-5-5",
                        "Model AI claude-opus-5-5 tidak bisa dipakai. Periksa akses API key ini di platform.claude.com.",
                        "Model AI claude-opus-5-5 tidak bisa dipakai. Hubungi pengelola proxy."},
                {429, "rate_limit_error", "rate limit of 30,000 input tokens per minute (model: claude-opus-5-5)",
                        "Terlalu banyak permintaan ke AI. Tunggu sebentar, lalu coba lagi.", "Terlalu banyak permintaan ke AI. Tunggu sebentar, lalu coba lagi."},
                {400, "invalid_request_error", "prompt is too long", "Layanan AI menolak permintaan ini (kode 400). Kalau teksnya panjang, coba persingkat.",
                        "Layanan AI menolak permintaan ini (kode 400). Kalau teksnya panjang, coba persingkat."},
                {529, "overloaded_error", "x", "Layanan AI sedang bermasalah (kode 529). Coba lagi sebentar lagi.",
                        "Layanan AI sedang bermasalah (kode 529). Coba lagi sebentar lagi."}};
        Assumptions.assumeTrue(ClaudeClientFactory.DEFAULT_MODEL.equals(ClaudeClientFactory.model()), "PINNACLE_MODEL diatur di environment");
        for (Object[] c : cases) {
            try (FakeProxy server = failing(c)) {
                System.setProperty("anthropic.baseUrl", server.url());
                assertEquals(c[3], message(null), c[2] + " (API key)");
                assertEquals(c[4], message(server.url()), c[2] + " (proxy)");
            }
        }

        Files.writeString(file, "model=claude-salah-ketik\n");
        String wrongModel = "Model AI claude-salah-ketik tidak bisa dipakai. Ganti atau hapus pilihan model di PINNACLE_MODEL atau config.properties.";
        try (FakeProxy server = failing(404, "not_found_error", "model: claude-salah-ketik")) {
            System.setProperty("anthropic.baseUrl", server.url());
            assertEquals(wrongModel, message(null));
        }
        try (FakeProxy server = failing(400, "invalid_request_error", "Model claude-salah-ketik tidak diizinkan di proxy ini.")) {
            assertEquals(wrongModel, message(server.url()));
        }

        FakeProxy closed = FakeProxy.answering("ok");
        closed.close();
        System.setProperty("anthropic.baseUrl", closed.url());
        assertEquals("Tidak bisa terhubung ke AI. Cek koneksi internet, lalu coba lagi.", message(null));
    }

    private static FakeProxy failing(Object... c) throws Exception {
        return new FakeProxy((int) c[0], "{\"type\":\"error\",\"error\":{\"type\":\"" + c[1] + "\",\"message\":\"" + c[2] + "\"}}");
    }

    /** @param url alamat proxy, atau null untuk API key */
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
