package com.rplbo.ukdw.todolistfix.util;

import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.NotFoundException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;

/** AI tidak menghasilkan jawaban yang bisa dipakai. Pesannya aman dan singkat untuk ditampilkan ke pengguna. */
public class AiException extends RuntimeException {
    public AiException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Pesan untuk pengguna dari kegagalan SDK. Isi pesan aslinya tidak dipakai karena bisa memuat data atau alamat. */
    public static AiException from(Exception e) {
        return e instanceof AiException ai ? ai : new AiException(messageFor(e), e);
    }

    private static String messageFor(Exception e) {
        if (e instanceof IllegalStateException) {
            return "AI belum aktif. Buka Agen AI, lalu klik Pengaturan AI untuk menghubungkannya.";
        }
        if (e instanceof UnauthorizedException || e instanceof PermissionDeniedException) {
            return "Kode akses AI ditolak. Periksa lagi kodenya di Pengaturan AI.";
        }
        if (e instanceof NotFoundException || e instanceof AnthropicInvalidDataException) {
            return "Alamat proxy tidak dikenali sebagai layanan AI. Periksa lagi alamatnya di Pengaturan AI.";
        }
        if (e instanceof RateLimitException) {
            return "Terlalu banyak permintaan ke AI. Tunggu sebentar, lalu coba lagi.";
        }
        if (e instanceof AnthropicServiceException api) {
            return "Layanan AI sedang bermasalah (kode " + api.statusCode() + "). Coba lagi sebentar lagi.";
        }
        return "Tidak bisa terhubung ke AI. Cek koneksi internet dan alamat proxy, lalu coba lagi.";
    }
}
