package com.rplbo.ukdw.todolistfix.util;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;

import java.util.Optional;

/**
 * Bantuan AI satu-langkah (saran tugas, prioritas, deskripsi kategori) memakai Claude.
 * Kredensial dan proxy diatur oleh {@link ClaudeClientFactory}; tidak ada key di kode.
 */
public class AiService {

    private static final long MAX_TOKENS = 2048;
    private static AnthropicClient client;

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

    private static synchronized AnthropicClient client() {
        if (client == null) client = ClaudeClientFactory.create();
        return client;
    }

    private static String ask(String prompt) {
        try {
            MessageCreateParams params = MessageCreateParams.builder()
                    .model(ClaudeClientFactory.model())
                    .maxTokens(MAX_TOKENS)
                    // Tugas ringan: effort rendah supaya cepat dan hemat.
                    .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                    .fallbacksDefault()
                    .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                    .addUserMessage(prompt)
                    .build();
            BetaMessage response = client().beta().messages().create(params);
            Optional<BetaStopReason> stop = response.stopReason();
            if (stop.isPresent() && stop.get().equals(BetaStopReason.REFUSAL)) {
                return "AI tidak bisa menjawab permintaan ini.";
            }
            StringBuilder text = new StringBuilder();
            response.content().forEach(block -> block.text().ifPresent(t -> text.append(t.text())));
            String result = text.toString().trim();
            return result.isEmpty() ? "AI tidak memberikan respons." : result;
        } catch (IllegalStateException e) {
            return "AI belum aktif: " + e.getMessage();
        } catch (AnthropicServiceException e) {
            return "Error API Claude (" + e.statusCode() + "). Coba lagi sebentar lagi.";
        } catch (Exception e) {
            return "Gagal terhubung ke AI: " + e.getMessage();
        }
    }
}
