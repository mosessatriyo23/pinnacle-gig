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
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Menjalankan {@link EvalCases} terhadap Claude sungguhan. BERBIAYA, jadi tidak ikut {@code mvn test}: namanya sengaja
 * tidak berakhiran Test, dan tetap dilewati tanpa {@code -Dpinnacle.eval.live=true}. Caranya ada di docs/evals/README.md.
 */
class AgentEval {

    /** Harga claude-opus-5-5 per sejuta token (US$), dicek 28 Des 2026 di platform.claude.com/docs/en/about-claude/pricing. */
    private static final double INPUT = 4, CACHE_WRITE = 5, CACHE_READ = 0.2, OUTPUT = 20;

    @TempDir
    Path tmp;

    static double usd(TokenUsage u) {
        return (u.input() * INPUT + u.cacheWrite() * CACHE_WRITE + u.cacheRead() * CACHE_READ + u.output() * OUTPUT) / 1_000_000;
    }

    @Test
    @EnabledIfSystemProperty(named = "pinnacle.eval.live", matches = "true")
    void everyBriefMeetsItsCriteria() throws Exception {
        String only = System.getProperty("pinnacle.eval.only", "");
        double maxUsd = Double.parseDouble(System.getProperty("pinnacle.eval.maxUsd", "4"));
        AnthropicClient client = ClaudeClientFactory.create();
        try {
            // Harganya hanya berlaku untuk model ini, jadi pengaturan model lain sengaja diabaikan.
            evaluate(EvalCases.ALL.stream().filter(c -> only.isEmpty() || List.of(only.split(",")).contains(c.id())).toList(),
                    params -> client.beta().messages().create(params), maxUsd, tmp, Path.of("target/evals"));
        } finally {
            client.close();
        }
    }

    /** Menulis laporan ke folder {@code reports}, lalu gagal bila ada kriteria yang tidak terpenuhi. */
    static void evaluate(List<EvalCases.Case> cases, AgentOrchestrator.MessageSender claude, double maxUsd, Path work, Path reports) throws Exception {
        assertFalse(cases.isEmpty(), "Tidak ada brief dengan nama itu");
        StringBuilder rows = new StringBuilder();
        List<String> failed = new ArrayList<>();
        double cost = 0;
        String stopped = "";
        for (EvalCases.Case c : cases) {
            if (cost >= maxUsd) {
                stopped = "Dihentikan sebelum " + c.id() + " karena batas biaya US$" + maxUsd + " tercapai.";
                break;
            }
            EvalCases.Outcome o = EvalCases.run(c, claude, ClaudeClientFactory.DEFAULT_MODEL, work);
            AgentRunResult r = o.result();
            cost += usd(r.usage());
            List<String> problems = EvalCases.failures(c, o);
            if (!problems.isEmpty()) failed.add(c.id() + ": " + String.join("; ", problems));
            rows.append(String.format(Locale.ROOT, "| %s | %d/%d | %d | %d | %d | %.3f | %s |%n", c.id(), c.checks().size() - problems.size(), c.checks().size(),
                    r.iterations(), r.usage().cacheRead(), r.usage().output(), usd(r.usage()), problems.isEmpty() ? "-" : String.join("; ", problems)));
            if (r.status() == AgentRunResult.Status.FAILED && r.usage().equals(TokenUsage.NONE)) {
                stopped = "Dihentikan karena Claude tidak bisa dihubungi: " + r.error();
                break;
            }
        }
        LocalDateTime now = LocalDateTime.now();
        String report = String.format(Locale.ROOT, "# Hasil evaluasi agen, %s%n%nModel %s, biaya US$%.2f. %s%n%n"
                        + "| Brief | Kriteria | Permintaan | Cache dibaca | Output | US$ | Tidak terpenuhi |%n|---|---|---|---|---|---|---|%n%s",
                now.toLocalDate(), ClaudeClientFactory.DEFAULT_MODEL, cost, stopped, rows);
        Files.createDirectories(reports);
        Files.writeString(reports.resolve("hasil-" + now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".md"), report);
        assertEquals("", stopped);
        assertEquals(List.of(), failed);
    }
}
