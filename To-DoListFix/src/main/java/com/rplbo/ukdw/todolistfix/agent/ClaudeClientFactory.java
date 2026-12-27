package com.rplbo.ukdw.todolistfix.agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Properties;

/**
 * Membuat klien Claude. Tidak ada kredensial yang ditanam di kode.
 *
 * Dua mode:
 * 1. Langsung ke Anthropic: SDK membaca ANTHROPIC_API_KEY dari environment.
 * 2. Lewat proxy (untuk juri / demo): PINNACLE_API_BASE_URL + PINNACLE_ACCESS_CODE.
 *    Key Anthropic asli hanya ada di server proxy; aplikasi cukup memegang kode akses.
 *
 * Setiap nilai bisa diisi lewat environment variable atau file
 * ~/PinnacleGig/config.properties (kunci: api.base_url, access_code, model).
 * Dialog "Pengaturan AI" menulis ke file yang sama.
 */
public final class ClaudeClientFactory {

    public static final String DEFAULT_MODEL = "claude-opus-5-5";
    private static final String BASE_URL_ENV = "PINNACLE_API_BASE_URL";
    private static final String ACCESS_CODE_ENV = "PINNACLE_ACCESS_CODE";
    private static final String BASE_URL_KEY = "api.base_url";
    private static final String ACCESS_CODE_KEY = "access_code";

    private ClaudeClientFactory() {}

    /** Lokasi file pengaturan. {@code -Dpinnacle.config=...} dipakai pengujian supaya tidak menyentuh file asli. */
    public static Path configFile() {
        String path = System.getProperty("pinnacle.config");
        return path != null ? Path.of(path) : Path.of(System.getProperty("user.home"), "PinnacleGig", "config.properties");
    }

    /** @throws IllegalStateException bila AI belum aktif, lihat {@link #isActive()}. */
    public static AnthropicClient create() {
        if (!isActive()) throw new IllegalStateException("AI belum aktif.");
        String baseUrl = baseUrl();
        String accessCode = accessCode();
        if (baseUrl == null) return AnthropicOkHttpClient.builder().fromEnv().build();
        return accessCode != null
                ? AnthropicOkHttpClient.builder().baseUrl(baseUrl).apiKey(accessCode).build()
                : AnthropicOkHttpClient.builder().fromEnv().baseUrl(baseUrl).build();
    }

    /** Klien untuk tes koneksi: gagal cepat dan tidak mencoba ulang. */
    public static AnthropicClient createForTest(String baseUrl, String accessCode) {
        return AnthropicOkHttpClient.builder().baseUrl(baseUrl).apiKey(accessCode)
                .maxRetries(0).timeout(Duration.ofSeconds(30)).build();
    }

    /** Ada kredensial yang bisa dipakai. Belum tentu benar; itu baru ketahuan saat dipakai. */
    public static boolean isActive() {
        return baseUrl() != null && accessCode() != null || hasEnv("ANTHROPIC_API_KEY") || hasEnv("ANTHROPIC_AUTH_TOKEN");
    }

    /** Alamat atau kode akses diatur lewat environment variable, sehingga isi file tidak dipakai. */
    public static boolean proxySetByEnvironment() {
        return hasEnv(BASE_URL_ENV) || hasEnv(ACCESS_CODE_ENV);
    }

    /** Alamat proxy yang berlaku, atau null. */
    public static String baseUrl() { return setting(BASE_URL_ENV, BASE_URL_KEY); }

    /** Kode akses yang berlaku, atau null. Jangan ditulis ke log atau pesan. */
    public static String accessCode() { return setting(ACCESS_CODE_ENV, ACCESS_CODE_KEY); }

    public static String model() {
        String m = setting("PINNACLE_MODEL", "model");
        return m == null ? DEFAULT_MODEL : m;
    }

    /**
     * Merapikan alamat proxy yang diketik pengguna.
     *
     * @throws IllegalArgumentException dengan pesan untuk pengguna bila alamatnya tidak bisa dipakai.
     */
    public static String normalizeBaseUrl(String text) {
        String url = text.trim();
        if (!url.contains("://")) url = "https://" + url;
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Alamat proxy tidak sah. Contoh: https://nama-proxy.workers.dev");
        }
        boolean local = "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Alamat proxy tidak sah. Contoh: https://nama-proxy.workers.dev");
        }
        // Lewat http, kode akses bisa dibaca orang lain di jaringan yang sama.
        if (!"https".equals(uri.getScheme()) && !("http".equals(uri.getScheme()) && local)) {
            throw new IllegalArgumentException("Alamat proxy harus diawali https://");
        }
        return url.replaceAll("/+$", "");
    }

    /** Menyimpan alamat dan kode akses tanpa mengubah kunci lain; null menghapus nilainya. */
    public static void saveProxy(String baseUrl, String accessCode) throws IOException {
        Path file = configFile().toAbsolutePath();
        Properties p = Files.isRegularFile(file) ? read(file) : new Properties();
        put(p, BASE_URL_KEY, baseUrl);
        put(p, ACCESS_CODE_KEY, accessCode);
        Files.createDirectories(file.getParent());
        // Ditulis ke file lain dulu supaya pengaturan lama tidak rusak bila penulisan terputus.
        Path next = Files.createTempFile(file.getParent(), "config", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(next)) {
                p.store(out, "Pengaturan Pinnacle Gig");
            }
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(next);
        }
    }

    private static void put(Properties p, String key, String value) {
        if (value == null) p.remove(key); else p.setProperty(key, value);
    }

    private static Properties read(Path file) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        } catch (IllegalArgumentException e) {
            throw new IOException("Isi file pengaturan tidak bisa dibaca", e);
        }
        return p;
    }

    private static boolean hasEnv(String name) {
        String value = System.getenv(name);
        return value != null && !value.isBlank();
    }

    /** Nilai dari environment variable, kalau tidak ada dari config.properties. */
    private static String setting(String envName, String propertyName) {
        if (hasEnv(envName)) return System.getenv(envName).trim();
        Path file = configFile();
        if (!Files.isRegularFile(file)) return null;
        try {
            String v = read(file).getProperty(propertyName);
            return v == null || v.isBlank() ? null : v.trim();
        } catch (IOException e) {
            return null;
        }
    }
}
