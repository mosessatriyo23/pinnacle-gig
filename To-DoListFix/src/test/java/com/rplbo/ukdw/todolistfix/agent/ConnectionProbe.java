package com.rplbo.ukdw.todolistfix.agent;

import com.rplbo.ukdw.todolistfix.util.AiException;
import com.rplbo.ukdw.todolistfix.util.AiService;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Satu permintaan AI di proses terpisah, supaya environment variable-nya sungguhan dan bukan milik komputer penguji. */
final class ConnectionProbe {

    public static void main(String[] args) {
        String answer;
        try {
            answer = AiService.suggestTask("Logo", "");
        } catch (AiException e) {
            answer = "GAGAL: " + e.getMessage();
        }
        System.out.println(">" + answer);
        System.exit(0); // klien HTTP masih menyimpan thread
    }

    /** @return jawaban AI, atau "GAGAL: " diikuti pesan untuk pengguna. */
    static String run(Path config, Map<String, String> environment) throws Exception {
        List<String> classpath = new ArrayList<>();
        for (String property : List.of("jdk.module.path", "java.class.path", "surefire.test.class.path")) {
            String value = System.getProperty(property);
            if (value != null) classpath.addAll(List.of(value.split(File.pathSeparator)));
        }
        classpath.add(Path.of("target", "test-classes").toAbsolutePath().toString());
        Path arguments = config.resolveSibling("probe.args");
        // Daftar jar terlalu panjang untuk baris perintah Windows.
        Files.writeString(arguments, "-cp \"" + classpath.stream().distinct()
                .collect(Collectors.joining(File.pathSeparator)).replace("\\", "\\\\") + "\"");
        ProcessBuilder builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "@" + arguments, "-Dpinnacle.config=" + config, ConnectionProbe.class.getName());
        builder.environment().keySet().removeIf(k -> k.startsWith("ANTHROPIC_") || k.startsWith("PINNACLE_"));
        builder.environment().putAll(environment);
        Path output = config.resolveSibling("probe.out");
        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            fail("proses uji tidak selesai");
        }
        return Files.readAllLines(output, StandardCharsets.ISO_8859_1).stream().filter(l -> l.startsWith(">")).findFirst()
                .orElseThrow(() -> new AssertionError("proses uji tidak menjawab, kode " + process.exitValue())).substring(1);
    }
}
