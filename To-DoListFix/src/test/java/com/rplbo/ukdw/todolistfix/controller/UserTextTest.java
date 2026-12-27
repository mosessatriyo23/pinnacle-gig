package com.rplbo.ukdw.todolistfix.controller;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Aturan teks dan dialog yang mudah terlanggar lagi, diperiksa langsung di kode sumber. */
class UserTextTest {

    private static final Path JAVA = Path.of("src/main/java");
    /** Layar lama yang tidak bisa dibuka dari mana pun (F-24). */
    private static final Path FXML = Path.of("src/main/resources/com/rplbo/ukdw/todolistfix");
    private static final String DEAD_SCREEN = "EditKategoriController.java";

    private static List<String> matches(String regex) throws IOException {
        Pattern pattern = Pattern.compile(regex);
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(JAVA)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                if (file.endsWith(DEAD_SCREEN)) continue;
                String source = Files.readString(file);
                var m = pattern.matcher(source);
                while (m.find()) found.add(file.getFileName() + ": " + m.group().strip());
            }
        }
        return found;
    }

    @Test
    void everyDialogGoesThroughDialogUtil() throws IOException {
        assertEquals(List.of(), matches("new Alert\\("));
    }

    @Test
    void dialogsNeverShowRawExceptionMessages() throws IOException {
        // Pesan InvalidException ditulis untuk pengguna, jadi boleh.
        assertEquals(List.of("EditTugasController.java: DialogUtil.showWarning(\"Periksa isian\", e.getMessage()",
                        "TambahTugasController.java: DialogUtil.showWarning(\"Periksa isian\", e.getMessage()"),
                matches("DialogUtil\\.show\\w+\\([^;]*?getMessage\\(\\)").stream().sorted().toList());
    }

    @Test
    void confirmationsDoNotUseYesOrNo() throws IOException {
        assertEquals(List.of(), matches("\"(Ya|Tidak|Yes|No|OK)\""));
    }

    /** F-26: teks di layar memakai "tugas", "masuk", dan "batalkan", bukan padanan Inggris atau istilah program. */
    @Test
    void screensUseIndonesianWords() throws IOException {
        Pattern english = Pattern.compile("(?:text|promptText|accessibleText)=\"[^\"]*\\b(?i:tasks?|tool|undo|run|approve|live|login|logout|user|guest|kategori)\\b[^\"]*\"");
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(FXML)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".fxml") && !f.endsWith("editkategori.fxml")).toList()) {
                english.matcher(Files.readString(file)).results().forEach(m -> found.add(file.getFileName() + ": " + m.group()));
            }
        }
        assertEquals(List.of(), found);
    }
}
