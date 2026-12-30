package com.rplbo.ukdw.todolistfix.agent;

import com.anthropic.client.AnthropicClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Menjalankan {@link EvalCases} terhadap Claude sungguhan. BERBIAYA, jadi tidak ikut {@code mvn test}: namanya sengaja
 * tidak berakhiran Test, dan tetap dilewati tanpa {@code -Dpinnacle.eval.live=true}. Caranya ada di docs/evals/README.md.
 */
class AgentEval {

    private record Price(double input, double cacheWrite, double cacheRead, double output) {}

    /**
     * Harga per sejuta token (US$), dicek 28 Des 2026 di platform.claude.com/docs/en/about-claude/pricing. Harga Haiku
     * berlaku untuk permintaan sampai 100.000 token; permintaan agen jauh di bawah itu.
     */
    private static final Map<String, Price> PRICES = Map.of(
            "claude-opus-5-5", new Price(4, 5, 0.2, 20),
            "claude-haiku-5-5", new Price(0.1, 0.125, 0.01, 0.5));

    @TempDir
    Path tmp;

    static double usd(String model, TokenUsage u) {
        Price p = PRICES.get(model);
        return (u.input() * p.input() + u.cacheWrite() * p.cacheWrite() + u.cacheRead() * p.cacheRead() + u.output() * p.output()) / 1_000_000;
    }

    @Test
    @EnabledIfSystemProperty(named = "pinnacle.eval.live", matches = "true")
    void everyBriefMeetsItsCriteria() throws Exception {
        String only = System.getProperty("pinnacle.eval.only", "");
        double maxUsd = Double.parseDouble(System.getProperty("pinnacle.eval.maxUsd", "4"));
        // PINNACLE_MODEL sengaja tidak dipakai, supaya model yang dinilai selalu disebut di perintahnya.
        List<String> models = models(System.getProperty("pinnacle.eval.model", ClaudeClientFactory.DEFAULT_MODEL));
        AnthropicClient client = ClaudeClientFactory.create();
        try {
            evaluate(models, EvalCases.ALL.stream().filter(c -> only.isEmpty() || List.of(only.split(",")).contains(c.id())).toList(),
                    params -> client.beta().messages().create(params), maxUsd, tmp, Path.of("target/evals"));
        } finally {
            client.close();
        }
    }

    /** Nama model dipisah koma. Model tanpa daftar harga ditolak, karena batas biayanya tidak bisa dijaga. */
    static List<String> models(String text) {
        List<String> models = Arrays.stream(text.split(",")).map(String::trim).filter(m -> !m.isEmpty()).distinct().toList();
        assertFalse(models.isEmpty(), "Tidak ada model yang dipilih");
        for (String m : models) assertTrue(PRICES.containsKey(m), "Harga " + m + " belum ada di AgentEval. Yang tersedia: " + PRICES.keySet());
        return models;
    }

    /**
     * Menjalankan brief yang sama untuk setiap model, menulis satu laporan ke folder {@code reports}, lalu gagal bila ada
     * kriteria yang tidak terpenuhi. {@code maxUsd} berlaku untuk semua model bersama-sama.
     */
    static void evaluate(List<String> models, List<EvalCases.Case> cases, AgentOrchestrator.MessageSender claude, double maxUsd,
                         Path work, Path reports) throws Exception {
        assertFalse(cases.isEmpty(), "Tidak ada brief dengan nama itu");
        StringBuilder summary = new StringBuilder(), details = new StringBuilder();
        List<String> failed = new ArrayList<>();
        double total = 0;
        String stopped = "";
        for (String model : models) {
            StringBuilder rows = new StringBuilder();
            int ran = 0, passed = 0, met = 0, criteria = 0, requests = 0;
            double cost = 0;
            for (EvalCases.Case c : cases) {
                if (total >= maxUsd) {
                    stopped = "Dihentikan sebelum " + c.id() + " (" + model + ") karena batas biaya US$" + maxUsd + " tercapai.";
                    break;
                }
                EvalCases.Outcome o = EvalCases.run(c, claude, model, work);
                AgentRunResult r = o.result();
                double usd = usd(model, r.usage());
                List<String> problems = EvalCases.failures(c, o);
                int ok = c.checks().size() - problems.size();
                total += usd;
                cost += usd;
                ran++;
                met += ok;
                criteria += c.checks().size();
                requests += r.iterations();
                if (problems.isEmpty()) passed++;
                else failed.add(model + ", " + c.id() + ": " + String.join("; ", problems));
                rows.append(String.format(Locale.ROOT, "| %s | %d/%d | %d | %d | %d | %.4f | %s |%n", c.id(), ok, c.checks().size(),
                        r.iterations(), r.usage().cacheRead(), r.usage().output(), usd, problems.isEmpty() ? "-" : String.join("; ", problems)));
                if (r.status() == AgentRunResult.Status.FAILED && r.usage().equals(TokenUsage.NONE)) {
                    stopped = "Dihentikan karena permintaan ke " + model + " gagal: " + r.error();
                    break;
                }
            }
            if (ran > 0) {
                summary.append(String.format(Locale.ROOT, "| %s | %d/%d | %d/%d | %d | %.4f |%n", model, passed, ran, met, criteria, requests, cost));
                details.append(String.format("%n## %s%n%n| Brief | Kriteria | Permintaan | Cache dibaca | Output | US$ | Tidak terpenuhi |%n"
                        + "|---|---|---|---|---|---|---|%n%s", model, rows));
            }
            if (!stopped.isEmpty()) break;
        }
        LocalDateTime now = LocalDateTime.now();
        String report = String.format(Locale.ROOT, "# Hasil evaluasi agen, %s%n%nBiaya total US$%.4f. %s%n%n"
                        + "| Model | Brief lulus | Kriteria | Permintaan | US$ |%n|---|---|---|---|---|%n%s%s",
                now.toLocalDate(), total, stopped, summary, details);
        Files.createDirectories(reports);
        Files.writeString(reports.resolve("hasil-" + now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".md"), report);
        assertEquals("", stopped);
        assertEquals(List.of(), failed);
    }
}
