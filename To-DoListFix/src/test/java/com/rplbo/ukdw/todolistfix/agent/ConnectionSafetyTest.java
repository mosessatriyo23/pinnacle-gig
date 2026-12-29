package com.rplbo.ukdw.todolistfix.agent;

import com.rplbo.ukdw.todolistfix.FakeProxy;
import com.rplbo.ukdw.todolistfix.util.AiException;
import com.rplbo.ukdw.todolistfix.util.AiService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** N-22: brief, kode akses, dan API key tidak pernah dikirim tanpa enkripsi atau ke alamat yang bukan tujuannya. */
class ConnectionSafetyTest {

    /** Bukan key sungguhan; hanya dikirim ke server tiruan di komputer ini. */
    private static final String FAKE_KEY = "key-tiruan-untuk-test";

    @TempDir
    Path dir;
    private Path config;

    @BeforeEach
    void setUp() {
        config = dir.resolve("config.properties");
        System.setProperty("pinnacle.config", config.toString());
        AiService.useTransportForTests(null);
        AiService.reconnect();
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("pinnacle.config");
        AiService.reconnect();
    }

    private String messageFor(String settings) throws Exception {
        Files.writeString(config, settings);
        AiService.reconnect();
        assertFalse(ClaudeClientFactory.isActive(), settings);
        String message = assertThrows(AiException.class, () -> AiService.suggestTask("Logo", "")).getMessage();
        assertEquals(ClaudeClientFactory.problem(), message, "layar Agen AI dan pesan gagal harus sama");
        return message;
    }

    @Test
    void unencryptedAddressesInTheFileAreRefused() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.proxySetByEnvironment(), "PINNACLE_* di environment menang atas file");
        assertEquals("Alamat proxy harus diawali https://. Perbaiki di Pengaturan AI.",
                messageFor("api.base_url=http://proxy.example\naccess_code=kode-juri\n"));
        assertEquals("Alamat proxy harus diawali https://. Perbaiki di Pengaturan AI.",
                messageFor("api.base_url=http://127.0.0.1.example\naccess_code=kode-juri\n"), "hanya mirip alamat lokal");
        assertTrue(messageFor("api.base_url=https://a:b@proxy.example\naccess_code=kode-juri\n").startsWith("Alamat proxy tidak sah."));
    }

    @Test
    void secureAndLocalAddressesInTheFileStillWork() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.proxySetByEnvironment(), "PINNACLE_* di environment menang atas file");
        for (String url : new String[]{"https://proxy.example", "HTTPS://proxy.example/", "proxy.example", "http://localhost:8787", "http://127.0.0.1:8787"}) {
            Files.writeString(config, "api.base_url=" + url + "\naccess_code=kode-juri\n");
            assertNull(ClaudeClientFactory.problem(), url);
            assertTrue(ClaudeClientFactory.isActive(), url);
            ClaudeClientFactory.create().close();
        }
    }

    /** N-29: tanpa ditutup, koneksi dan thread klien lama menganggur sampai lima menit. */
    @Test
    void closingTheAgentReleasesItsConnection() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.proxySetByEnvironment(), "PINNACLE_* di environment menang atas file");
        try (FakeProxy proxy = FakeProxy.answering("Selesai.")) {
            proxy.holdConnections = true;
            Files.writeString(config, "api.base_url=" + proxy.url() + "\naccess_code=kode-juri\n");
            try (AgentOrchestrator agent = AgentOrchestrator.createDefault()) {
                AgentRunResult result = agent.run("Logo", 1, null, () -> false);
                assertEquals("Selesai.", result.finalText());
                assertFalse(proxy.released.await(300, TimeUnit.MILLISECONDS), "koneksinya dipakai lagi selama run berjalan");
            }
            assertTrue(proxy.released.await(5, TimeUnit.SECONDS), "koneksi masih terbuka setelah agen ditutup");
        }
    }

    @Test
    void changingTheSettingsReleasesTheOldConnection() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.proxySetByEnvironment(), "PINNACLE_* di environment menang atas file");
        try (FakeProxy proxy = FakeProxy.answering("Jawaban")) {
            proxy.holdConnections = true;
            Files.writeString(config, "api.base_url=" + proxy.url() + "\naccess_code=kode-juri\n");
            assertEquals("Jawaban", AiService.suggestTask("Logo", ""));
            assertFalse(proxy.released.await(300, TimeUnit.MILLISECONDS), "koneksinya dipakai lagi oleh permintaan berikutnya");
            AiService.reconnect();
            assertTrue(proxy.released.await(5, TimeUnit.SECONDS), "koneksi lama masih terbuka");
        }
    }

    @Test
    void changingTheSettingsDoesNotBreakARunningRequest() throws Exception {
        Assumptions.assumeFalse(ClaudeClientFactory.proxySetByEnvironment(), "PINNACLE_* di environment menang atas file");
        CountDownLatch asked = new CountDownLatch(1);
        CountDownLatch answer = new CountDownLatch(1);
        AtomicInteger requests = new AtomicInteger();
        try (FakeProxy proxy = new FakeProxy(request -> {
            asked.countDown();
            try { answer.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { return new FakeProxy.Reply(0, ""); }
            // Jawaban pertama gagal, jadi SDK harus mencoba lagi dengan klien yang sudah ditutup.
            return requests.incrementAndGet() == 1 ? new FakeProxy.Reply(500, "{}") : new FakeProxy.Reply(200, FakeProxy.message("Jawaban"));
        }, "")) {
            Files.writeString(config, "api.base_url=" + proxy.url() + "\naccess_code=kode-juri\n");
            CompletableFuture<String> request = CompletableFuture.supplyAsync(() -> AiService.suggestTask("Logo", ""));
            assertTrue(asked.await(10, TimeUnit.SECONDS));
            AiService.reconnect();
            answer.countDown();
            assertEquals("Jawaban", request.get(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void unencryptedAddressesFromTheEnvironmentAreRefused() throws Exception {
        assertEquals("GAGAL: Alamat proxy harus diawali https://. Perbaiki di Pengaturan AI.", ConnectionProbe.run(config,
                Map.of("PINNACLE_API_BASE_URL", "http://proxy.example", "PINNACLE_ACCESS_CODE", "kode-juri")));
    }

    @Test
    void theAnthropicKeyIsNeverSentToTheProxy() throws Exception {
        try (FakeProxy proxy = FakeProxy.answering("ok")) {
            String expected = "GAGAL: Alamat proxy sudah diisi, tetapi kode aksesnya belum. Lengkapi di Pengaturan AI.";
            assertEquals(expected, ConnectionProbe.run(config,
                    Map.of("PINNACLE_API_BASE_URL", proxy.url(), "ANTHROPIC_API_KEY", FAKE_KEY)));
            Files.writeString(config, "api.base_url=" + proxy.url() + "\napi_key=" + FAKE_KEY + "\n");
            assertEquals(expected, ConnectionProbe.run(config, Map.of("ANTHROPIC_API_KEY", FAKE_KEY)));
            assertEquals(0, proxy.requests.size(), "tidak ada yang boleh terkirim");
        }
    }

    @Test
    void theProxyOnlyReceivesTheAccessCode() throws Exception {
        Files.writeString(config, "api_key=" + FAKE_KEY + "\n");
        try (FakeProxy proxy = FakeProxy.answering("dari proxy")) {
            assertEquals("dari proxy", ConnectionProbe.run(config, Map.of("PINNACLE_API_BASE_URL", proxy.url(),
                    "PINNACLE_ACCESS_CODE", "kode-juri", "ANTHROPIC_API_KEY", FAKE_KEY, "ANTHROPIC_AUTH_TOKEN", FAKE_KEY)));
            assertEquals(1, proxy.requests.size());
            assertTrue(proxy.requests.get(0).contains("kode-juri"));
            assertFalse(proxy.requests.get(0).contains(FAKE_KEY), "API key ikut terkirim ke proxy");
        }
    }

    /** Mode langsung: tanpa alamat proxy, SDK memakai ANTHROPIC_API_KEY. ANTHROPIC_BASE_URL mengarahkannya ke server tiruan. */
    @Test
    void directModeWithAnApiKeyStillWorks() throws Exception {
        try (FakeProxy anthropic = FakeProxy.answering("dari Claude tiruan")) {
            assertEquals("dari Claude tiruan", ConnectionProbe.run(config,
                    Map.of("ANTHROPIC_API_KEY", FAKE_KEY, "ANTHROPIC_BASE_URL", anthropic.url())));
            assertTrue(anthropic.requests.get(0).contains(FAKE_KEY), "key dikirim seperti biasa");
            Files.writeString(config, "api_key=key-dari-file\n");
            assertEquals("dari Claude tiruan", ConnectionProbe.run(config, Map.of("ANTHROPIC_BASE_URL", anthropic.url())));
            assertTrue(anthropic.requests.get(1).contains("key-dari-file"));
            ConnectionProbe.run(config, Map.of("ANTHROPIC_API_KEY", FAKE_KEY, "ANTHROPIC_BASE_URL", anthropic.url()));
            assertFalse(anthropic.requests.get(2).contains("key-dari-file"), "environment variable menang atas file");
        }
        assertEquals("GAGAL: ANTHROPIC_BASE_URL harus diawali https://.", ConnectionProbe.run(config,
                Map.of("ANTHROPIC_API_KEY", FAKE_KEY, "ANTHROPIC_BASE_URL", "http://api.example")));
        assertEquals("GAGAL: ANTHROPIC_BASE_URL harus diawali https://.", ConnectionProbe.run(config,
                Map.of("ANTHROPIC_BASE_URL", "http://api.example")), "berlaku juga untuk key dari file");
    }
}
