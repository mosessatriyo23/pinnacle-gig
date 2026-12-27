package com.rplbo.ukdw.todolistfix.util;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bantuan AI satu-langkah (saran tugas, prioritas, deskripsi kategori) memakai Claude.
 * Kredensial dan proxy diatur oleh {@link ClaudeClientFactory}; tidak ada key di kode.
 * Kegagalan selalu berupa {@link AiException}, tidak pernah berupa teks jawaban.
 */
public class AiService {

    private static final long MAX_TOKENS = 2048;
    /** Cukup untuk membuktikan Claude menjawab; isi jawabannya tidak dipakai. */
    private static final long TEST_MAX_TOKENS = 16;
    private static AnthropicClient client;

    /** Mengirim prompt dan mengembalikan teks jawaban. */
    @FunctionalInterface
    public interface Transport {
        String send(String prompt);
    }

    private static volatile Transport transport = AiService::callClaude;

    /** Hanya untuk pengujian: ganti Claude dengan jawaban tiruan; null mengembalikan yang asli. */
    public static void useTransportForTests(Transport fake) {
        transport = fake != null ? fake : AiService::callClaude;
    }

    private static final Pattern PRIORITY_ANSWER = Pattern.compile(
            "^[^\\p{L}]*(TIDAK\\s+PRIORITAS|PRIORITAS)\\b(?!\\s*/)(?!\\W*:\\W*(?:TIDAK|BUKAN)\\b)");

    /** Keputusan dari awal jawaban {@link #suggestPriority}; kosong bila jawabannya tidak jelas. */
    public static Optional<Boolean> parsePriority(String answer) {
        if (answer == null) return Optional.empty();
        Matcher m = PRIORITY_ANSWER.matcher(answer.toUpperCase(Locale.ROOT));
        return m.find() ? Optional.of(!m.group(1).startsWith("TIDAK")) : Optional.empty();
    }

    /** Pesan untuk ditampilkan saat permintaan AI gagal. */
    public static String errorMessage(Throwable e) {
        return e instanceof AiException ? e.getMessage() : "Gagal mendapatkan jawaban AI. Coba lagi sebentar lagi.";
    }

    public static String suggestTask(String judul, String deskripsi) {
        String prompt = "Kamu adalah asisten produktivitas cerdas. " +
                "Berdasarkan tugas berikut, berikan saran singkat (2-3 kalimat) tentang: " +
                "1) Cara mengerjakan tugas ini secara efektif, " +
                "2) Estimasi waktu yang dibutuhkan, " +
                "3) Tips khusus jika ada. " +
                "Tugas: \"" + judul + "\". " +
                (deskripsi != null && !deskripsi.isEmpty() ? "Deskripsi: \"" + deskripsi + "\"." : "") +
                " Jawab dalam Bahasa Indonesia, singkat dan actionable.";
        return ask(prompt);
    }

    public static String suggestPriority(String judul, String deskripsi, String deadline) {
        String prompt = "Kamu adalah asisten produktivitas. " +
                "Berdasarkan tugas ini, tentukan apakah perlu ditandai sebagai PRIORITAS. " +
                "Jawab dengan format: [PRIORITAS/TIDAK PRIORITAS] - alasan singkat (1 kalimat). " +
                "Tugas: \"" + judul + "\". " +
                (deskripsi != null && !deskripsi.isEmpty() ? "Deskripsi: \"" + deskripsi + "\". " : "") +
                (deadline != null && !deadline.isEmpty() ? "Deadline: " + deadline + "." : "") +
                " Jawab dalam Bahasa Indonesia.";
        return ask(prompt);
    }

    public static String suggestKategoriDescription(String namaKategori) {
        String prompt = "Kamu adalah asisten produktivitas. " +
                "Buatkan deskripsi singkat (1-2 kalimat) yang menarik dan informatif untuk proyek freelance bernama: " +
                "\"" + namaKategori + "\". " +
                "Jawab dalam Bahasa Indonesia, langsung ke deskripsinya saja tanpa awalan.";
        return ask(prompt);
    }

    public static String improveKategoriDescription(String namaKategori, String deskripsiSaatIni) {
        String prompt = "Kamu adalah asisten produktivitas. " +
                "Perbaiki atau lengkapi deskripsi proyek freelance berikut agar lebih informatif dan menarik. " +
                "Nama Proyek: \"" + namaKategori + "\". " +
                "Deskripsi saat ini: \"" + (deskripsiSaatIni != null ? deskripsiSaatIni : "") + "\". " +
                "Berikan deskripsi yang lebih baik (1-2 kalimat). " +
                "Jawab dalam Bahasa Indonesia, langsung ke deskripsinya saja.";
        return ask(prompt);
    }

    public static String analyzePriorityTasks(String tasksSummary) {
        String prompt = "Kamu adalah asisten produktivitas cerdas. " +
                "Analisis daftar tugas prioritas berikut dan berikan: " +
                "1) Ringkasan singkat (1 kalimat), " +
                "2) Tugas mana yang sebaiknya dikerjakan pertama dan alasannya, " +
                "3) Satu tips produktivitas yang relevan. " +
                "Daftar tugas prioritas: " + tasksSummary + ". " +
                "Jawab dalam Bahasa Indonesia, maksimal 4 kalimat total.";
        return ask(prompt);
    }

    /** Permintaan berikutnya memakai pengaturan terbaru, tanpa membuka ulang aplikasi. */
    public static synchronized void reconnect() {
        client = null;
    }

    /**
     * Mengirim satu pesan sangat pendek lewat jalur yang sama dengan permintaan lain, jadi alamat, kode akses,
     * model, dan kuota ikut terperiksa. Memakai sedikit kuota.
     *
     * @throws AiException dengan pesan untuk pengguna bila gagal.
     */
    public static void testConnection(String baseUrl, String accessCode) {
        AnthropicClient test = ClaudeClientFactory.createForTest(baseUrl, accessCode);
        try {
            test.beta().messages().create(params("Balas: ok", TEST_MAX_TOKENS)).id();
        } catch (Exception e) {
            AppLog.error("Tes koneksi AI gagal", new AiException(null, e));
            throw AiException.from(e);
        } finally {
            test.close();
        }
    }

    private static synchronized AnthropicClient client() {
        if (client == null) client = ClaudeClientFactory.create();
        return client;
    }

    /** @throws AiException bila tidak ada jawaban yang bisa dipakai. */
    private static String ask(String prompt) {
        String answer;
        try {
            answer = transport.send(prompt);
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            AppLog.error("Permintaan AI gagal", new AiException(null, e));
            throw AiException.from(e);
        }
        if (answer == null || answer.isBlank()) throw new AiException("AI tidak memberikan jawaban. Coba lagi.", null);
        return answer.trim();
    }

    private static MessageCreateParams params(String prompt, long maxTokens) {
        return MessageCreateParams.builder()
                .model(ClaudeClientFactory.model())
                .maxTokens(maxTokens)
                // Tugas ringan: effort rendah supaya cepat dan hemat.
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                .fallbacksDefault()
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .addUserMessage(prompt)
                .build();
    }

    private static String callClaude(String prompt) {
        BetaMessage response = client().beta().messages().create(params(prompt, MAX_TOKENS));
        Optional<BetaStopReason> stop = response.stopReason();
        if (stop.isPresent() && stop.get().equals(BetaStopReason.REFUSAL)) {
            throw new AiException("AI tidak bisa menjawab permintaan ini.", null);
        }
        StringBuilder text = new StringBuilder();
        response.content().forEach(block -> block.text().ifPresent(t -> text.append(t.text())));
        return text.toString();
    }
}
