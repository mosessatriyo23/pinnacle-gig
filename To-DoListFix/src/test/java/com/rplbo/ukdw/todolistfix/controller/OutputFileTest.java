package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.RiskLevel;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** F-18: teks di log tidak bisa membuat aplikasi membuka file lain di komputer pengguna. */
class OutputFileTest {

    @TempDir
    Path tmp;
    private Path output;

    @BeforeEach
    void setUp() throws IOException {
        output = Files.createDirectories(tmp.resolve("output"));
        AgentSession.configure(null, () -> new PlanExecutor(DatabaseUtil::getConnection, output, PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4)));
    }

    @AfterEach
    void tearDown() { AgentScreens.clear(); }

    private static Path open(Object file) { return open("EXECUTED", RiskLevel.EXTERNAL, "Penawaran disimpan: " + file); }

    private static Path open(String status, RiskLevel risk, String result) {
        return ActivityLogController.outputFile(new ActivityLogController.Entry(
                1, "run", "generate_quotation", risk, "Penawaran", status, result, false, LocalDateTime.now()));
    }

    private static Path file(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        return Files.writeString(path, "isi");
    }

    @Test
    void documentsInTheOutputFolderCanBeOpened() throws IOException {
        for (String name : new String[]{"penawaran-kopi.html", "email-rina.txt", "PENAWARAN.HTML"}) {
            Path document = file(output.resolve(name));
            assertEquals(document.toRealPath(), open(document), name);
        }
        Path document = output.resolve("penawaran-kopi.html");
        assertNull(open("UNDONE", RiskLevel.EXTERNAL, "Penawaran disimpan: " + document));
        assertNull(open("EXECUTED", RiskLevel.WRITE, "Penawaran disimpan: " + document));
        Files.delete(document);
        assertNull(open(document), "file yang sudah dihapus");
    }

    @Test
    void filesOutsideTheOutputFolderAreRefused() throws IOException {
        assertNull(open(file(tmp.resolve("rahasia.txt"))));
        assertNull(open(file(tmp.resolve("output-lain").resolve("mirip.html"))), "awalan nama folder yang sama");
        assertNull(open(output));
        assertNull(open("bukan : path | sah"));
    }

    @Test
    void dotDotCannotLeaveTheOutputFolder() throws IOException {
        file(tmp.resolve("rahasia.txt"));
        assertNull(open(output.resolve("..").resolve("rahasia.txt")));
        Path inside = file(output.resolve("penawaran.html"));
        assertEquals(inside.toRealPath(), open(output.resolve("..").resolve("output").resolve("penawaran.html")));
    }

    @Test
    void otherFileTypesAreRefused() throws IOException {
        for (String name : new String[]{"alat.exe", "skrip.bat", "penawaran.html.lnk", "tanpa-ekstensi", "halaman.hta"}) {
            assertNull(open(file(output.resolve(name))), name);
        }
    }

    @Test
    void aLinkToAFileOutsideIsRefused() throws IOException {
        Path secret = file(tmp.resolve("rahasia.txt"));
        Path link = output.resolve("penawaran.html");
        boolean linked;
        try {
            Files.createSymbolicLink(link, secret);
            linked = true;
        } catch (IOException | UnsupportedOperationException e) {
            linked = false;
        }
        assumeTrue(linked, "Windows butuh izin khusus untuk membuat symlink");
        assertNull(open(link));
    }
}
