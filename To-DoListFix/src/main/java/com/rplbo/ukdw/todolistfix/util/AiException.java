package com.rplbo.ukdw.todolistfix.util;

import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.NotFoundException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

/** AI tidak menghasilkan jawaban yang bisa dipakai. Pesannya aman dan singkat untuk ditampilkan ke pengguna. */
public class AiException extends RuntimeException {
    public AiException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Seperti {@link #from(Exception, boolean)}, untuk pengaturan yang sedang berlaku. */
    public static AiException from(Exception e) {
        return from(e, ClaudeClientFactory.usesProxy(), ClaudeClientFactory.usesBuiltIn());
    }

    /**
     * Pesan untuk pengguna dari kegagalan SDK. Isi pesan aslinya tidak ditampilkan karena bisa memuat data atau alamat.
     *
     * @param proxy permintaannya lewat proxy; false bila memakai API key Anthropic. Langkah perbaikannya berbeda.
     */
    public static AiException from(Exception e, boolean proxy) {
        return from(e, proxy, false);
    }

    /** @param builtIn proxy-nya dari koneksi bawaan paket rilis, jadi kodenya tidak bisa diperbaiki pengguna */
    private static AiException from(Exception e, boolean proxy, boolean builtIn) {
        return e instanceof AiException ai ? ai : new AiException(messageFor(e, proxy, builtIn), e);
    }

    private static String messageFor(Exception e, boolean proxy, boolean builtIn) {
        if (e instanceof AnthropicServiceException api) {
            if (outOfCredit(api)) {
                return proxy ? "Kredit AI milik pengelola proxy sudah habis. Hubungi pengelola proxy."
                        : "Kredit atau batas belanja API key ini sudah habis. Periksa bagian Billing di platform.claude.com.";
            }
            String model = ClaudeClientFactory.model();
            // Pesan 429 juga sering menyebut nama model, padahal penyebabnya batas pemakaian.
            if (List.of(400, 403, 404).contains(api.statusCode()) && api.apiMessage().orElse("").contains(model)) {
                return "Model AI " + model + " tidak bisa dipakai. " + (!ClaudeClientFactory.DEFAULT_MODEL.equals(model)
                        ? "Ganti atau hapus pilihan model di PINNACLE_MODEL atau config.properties."
                        : proxy ? "Hubungi pengelola proxy." : "Periksa akses API key ini di platform.claude.com.");
            }
        }
        if (e instanceof UnauthorizedException || e instanceof PermissionDeniedException) {
            if (builtIn) {
                return "Koneksi AI bawaan sudah tidak berlaku. Hubungkan AI dengan API key Anthropic milikmu di Pengaturan AI.";
            }
            if (proxy) return "Kode akses AI ditolak. Periksa lagi kodenya di Pengaturan AI.";
            return e instanceof UnauthorizedException ? "API key ditolak. Periksa lagi key-nya di Pengaturan AI."
                    : "API key ini tidak punya izin memakai layanan AI. Periksa aksesnya di platform.claude.com.";
        }
        if (e instanceof NotFoundException || e instanceof AnthropicInvalidDataException) {
            return proxy ? "Alamat proxy tidak dikenali sebagai layanan AI. Periksa lagi alamatnya di Pengaturan AI."
                    : "Jawaban layanan AI tidak dikenali. Coba lagi sebentar lagi.";
        }
        if (e instanceof RateLimitException limit) {
            Duration wait = retryAfter(limit);
            return wait.compareTo(Duration.ofMinutes(2)) < 0 ? "Terlalu banyak permintaan ke AI. Tunggu sebentar, lalu coba lagi."
                    : "Batas pemakaian AI sudah tercapai. Coba lagi dalam " + AttemptLimiter.text(wait)
                            + (builtIn ? ", atau pakai API key Anthropic milikmu di Pengaturan AI." : ".");
        }
        if (e instanceof AnthropicServiceException api) {
            return api.statusCode() == 400 || api.statusCode() == 413 // mengulang permintaan yang sama tidak menolong
                    ? "Layanan AI menolak permintaan ini (kode " + api.statusCode() + "). Kalau teksnya panjang, coba persingkat."
                    : "Layanan AI sedang bermasalah (kode " + api.statusCode() + "). Coba lagi sebentar lagi.";
        }
        return "Tidak bisa terhubung ke AI. Cek koneksi internet" + (proxy ? " dan alamat proxy" : "") + ", lalu coba lagi.";
    }

    /**
     * Kredit prabayar atau batas belanja habis, jadi menunggu sebentar tidak menolong. Anthropic memakai beberapa kode
     * untuk ini (400, 402, dan 429), dan yang 400 hanya bisa dikenali dari kalimatnya.
     */
    private static boolean outOfCredit(AnthropicServiceException api) {
        String message = api.apiMessage().orElse("").toLowerCase(Locale.ROOT);
        return api.statusCode() == 402 || api.errorCode().filter("enforced_spend_limit_reached"::equals).isPresent()
                || message.contains("credit balance is too low") || message.contains("api usage limits");
    }

    /** Jeda yang diminta layanan, misalnya sampai batas harian proxy terbuka lagi; nol bila tidak disebut. */
    private static Duration retryAfter(RateLimitException limit) {
        String seconds = limit.headers().values("retry-after").stream().findFirst().orElse("");
        return seconds.matches("\\d{1,6}") ? Duration.ofSeconds(Long.parseLong(seconds)) : Duration.ZERO;
    }
}
