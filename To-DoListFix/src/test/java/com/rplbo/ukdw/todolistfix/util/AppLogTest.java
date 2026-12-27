package com.rplbo.ukdw.todolistfix.util;

import com.anthropic.core.JsonValue;
import com.anthropic.core.http.Headers;
import com.anthropic.errors.InternalServerException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Map;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Log ke file: berguna untuk mencari penyebab, tanpa membocorkan isi brief atau rahasia. */
class AppLogTest {

    @TempDir
    Path tmp;

    @AfterEach
    void tearDown() {
        AppLog.close();
        Logger.getLogger("com.rplbo.ukdw.todolistfix").setUseParentHandlers(true);
    }

    private String log() throws Exception {
        return Files.readString(tmp.resolve("logs/pinnacle-0.log"), StandardCharsets.UTF_8);
    }

    @Test
    void errorsAreWrittenWithCauseAndStackTrace() throws Exception {
        AppLog.init(tmp.resolve("logs"));
        AppLog.error("Gagal memuat tugas — é", new IllegalStateException("isi rahasia", new SQLException("[SQLITE_BUSY] database is locked")));
        String text = log();
        assertTrue(text.contains("Gagal memuat tugas — é"), text);
        assertTrue(text.contains("[SQLITE_BUSY] database is locked"), text);
        assertTrue(text.contains("AppLogTest.errorsAreWritten"), text);
        assertFalse(text.contains("isi rahasia"), "pesan yang bisa berisi data pengguna tidak ditulis: " + text);
    }

    @Test
    void aiErrorsOnlyShowTheTypeAndStatusCode() throws Exception {
        AppLog.init(tmp.resolve("logs"));
        InternalServerException api = InternalServerException.builder().statusCode(529)
                .headers(Headers.builder().build())
                .body(JsonValue.from(Map.of("error", "brief Kopi Senja"))).build();
        AppLog.error("Permintaan AI gagal", new AiException("Layanan AI bermasalah", api));
        String text = log();
        assertTrue(text.contains("InternalServerException"), text);
        assertTrue(text.contains("529"), text);
        assertFalse(text.contains("Kopi Senja"), text);
    }

    @Test
    void oldLogsAreRotatedAndLimited() throws Exception {
        AppLog.init(tmp.resolve("logs"));
        // Hanya ke file: 7 MB di konsol membuat test di GitHub Actions berjalan lebih dari 10 menit.
        Logger.getLogger("com.rplbo.ukdw.todolistfix").setUseParentHandlers(false);
        String line = "x".repeat(100_000);
        for (int i = 0; i < 70; i++) AppLog.info(line);
        try (Stream<Path> files = Files.list(tmp.resolve("logs"))) {
            assertEquals(5, files.filter(p -> p.toString().endsWith(".log")).count());
        }
    }

    @Test
    void unwritableFolderDoesNotStopTheApp() throws Exception {
        Path file = Files.writeString(tmp.resolve("bukan-folder"), "");
        assertDoesNotThrow(() -> AppLog.init(file.resolve("logs")));
        assertDoesNotThrow(() -> AppLog.warn("tetap jalan"));
    }

    @Test
    void damagedDatabaseIsExplainedAndLeftAlone() throws Exception {
        Path db = tmp.resolve("rusak.sqlite");
        String content = "ini bukan database ".repeat(200);
        Files.writeString(db, content);
        DatabaseUtil.useDatabaseUrlForTests("jdbc:sqlite:" + db);
        Exception e = assertThrows(Exception.class, DatabaseUtil::initializeDatabase);
        String message = DatabaseUtil.startupProblem(e);
        assertTrue(message.contains("rusak"), message);
        assertTrue(message.contains(db.toString()), message);
        assertTrue(message.contains("Ganti nama"), message);
        assertEquals(content, Files.readString(db));
    }

    @Test
    void missingFolderIsExplained() {
        Path db = tmp.resolve("tidak/ada/pinnacle.sqlite");
        DatabaseUtil.useDatabaseUrlForTests("jdbc:sqlite:" + db);
        Exception e = assertThrows(Exception.class, DatabaseUtil::initializeDatabase);
        String message = DatabaseUtil.startupProblem(e);
        assertTrue(message.contains("tidak bisa dibuka"), message);
        assertTrue(message.contains(db.toString()), message);
    }
}
