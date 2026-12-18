package com.rplbo.ukdw.todolistfix.agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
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
 */
public final class ClaudeClientFactory {

    public static final String DEFAULT_MODEL = "claude-opus-5-5";
    public static final Path CONFIG_FILE = Path.of(System.getProperty("user.home"), "PinnacleGig", "config.properties");

    private ClaudeClientFactory() {}

    public static AnthropicClient create() {
        String baseUrl = setting("PINNACLE_API_BASE_URL", "api.base_url");
        String accessCode = setting("PINNACLE_ACCESS_CODE", "access_code");
        if (baseUrl != null) {
            AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder().baseUrl(baseUrl);
            if (accessCode != null) return builder.apiKey(accessCode).build();
            return builder.fromEnv().baseUrl(baseUrl).build();
        }
        if (System.getenv("ANTHROPIC_API_KEY") == null && System.getenv("ANTHROPIC_AUTH_TOKEN") == null) {
            throw new IllegalStateException("Kredensial Claude belum diatur. Set ANTHROPIC_API_KEY, atau isi "
                    + "api.base_url dan access_code di " + CONFIG_FILE + " untuk memakai proxy.");
        }
        return AnthropicOkHttpClient.builder().fromEnv().build();
    }

    public static String model() {
        String m = setting("PINNACLE_MODEL", "model");
        return m == null ? DEFAULT_MODEL : m;
    }

    /** Nilai dari environment variable, kalau tidak ada dari config.properties. */
    static String setting(String envName, String propertyName) {
        String env = System.getenv(envName);
        if (env != null && !env.isBlank()) return env.trim();
        if (!Files.isRegularFile(CONFIG_FILE)) return null;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
            p.load(in);
        } catch (Exception e) {
            return null;
        }
        String v = p.getProperty(propertyName);
        return v == null || v.isBlank() ? null : v.trim();
    }
}
