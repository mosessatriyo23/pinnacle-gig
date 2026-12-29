package com.rplbo.ukdw.todolistfix;

import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** F-24: file layar dan gambar yang tidak dipakai tidak ikut ke paket rilis, dan semua layar yang tersisa bisa dibuka. */
class ScreenFilesTest {

    private static final Path JAVA = Path.of("src/main/java");
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path SCREENS = RESOURCES.resolve("com/rplbo/ukdw/todolistfix");

    @TempDir
    Path tmp;

    @AfterEach
    void tearDown() { SessionHelper.setCurrentUser(-1); }

    private static List<Path> files(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).toList();
        }
    }

    private static String name(Path file) { return file.getFileName().toString(); }

    @Test
    void everyResourceIsUsedByTheCode() throws IOException {
        StringBuilder code = new StringBuilder();
        for (Path file : files(JAVA)) {
            assertTrue(name(file).endsWith(".java"), file + " tidak ikut dikemas, jadi tidak pernah dipakai");
            code.append(Files.readString(file));
        }
        List<String> unused = new ArrayList<>();
        for (Path file : files(RESOURCES)) {
            String screen = "\"" + name(file).replace(".fxml", "") + "\""; // ShellSupport memanggil layar tanpa akhiran
            if (code.indexOf(name(file)) < 0 && code.indexOf(screen) < 0) unused.add(name(file));
        }
        assertEquals(List.of(), unused);
    }

    @Test
    void everyScreenOpens() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        List<String> opened = new ArrayList<>();
        for (Path file : files(SCREENS)) {
            String screen = name(file).replace(".fxml", "");
            assertNotNull(fx(() -> load(screen)).controller(), screen);
            opened.add(screen);
        }
        assertEquals(17, opened.size(), opened.toString());
    }
}
