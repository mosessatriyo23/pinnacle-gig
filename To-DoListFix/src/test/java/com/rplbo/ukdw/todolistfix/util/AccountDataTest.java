package com.rplbo.ukdw.todolistfix.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/** F-28: ekspor dan hapus akun hanya menyentuh data akun itu. */
class AccountDataTest {

    private static final int RINA = 1, BUDI = 2;

    @TempDir
    Path dir;
    private Path database;

    @BeforeEach
    void setUp() throws Exception {
        database = dir.resolve("akun.sqlite");
        DatabaseUtil.useDatabaseUrlForTests("jdbc:sqlite:" + database.toString().replace('\\', '/'));
        try (Connection c = DatabaseUtil.getConnection()) {
            DatabaseUtil.initializeDatabase(c);
            account(c, RINA, "rina");
            account(c, BUDI, "budi");
        }
    }

    /** Satu baris di setiap tabel milik akun; semua isinya memuat nama akunnya. */
    private static void account(Connection c, int id, String name) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("INSERT INTO users (id, username, password) VALUES (" + id + ", '" + name + "', 'hash-password-" + name + "')");
            st.execute("INSERT INTO kategori (id, nama_kategori, deskripsi, user_id, client_name, fee) VALUES (" + id * 10 + ", 'Proyek " + name
                    + "', 'Catatan \"" + name + "\" é', " + id + ", 'Klien " + name + "', 1500000)");
            st.execute("INSERT INTO task (id, judul, idUser, kategori_id, deadline, estimasi_jam) VALUES (" + id * 100 + ", 'Tugas " + name
                    + "', " + id + ", " + id * 10 + ", '2027-01-15T23:59', 4.5), (" + (id * 100 + 1) + ", 'Tanpa proyek " + name + "', " + id + ", NULL, NULL, NULL)");
            st.execute("INSERT INTO agent_log (user_id, run_id, tool_name, risk, input_json, summary, status, created_at) VALUES (" + id
                    + ", 'run-" + name + "', 'create_task', 'WRITE', '{}', 'Ringkasan " + name + "', 'EXECUTED', '2027-01-04T09:00')");
            st.execute("INSERT INTO quotation_profile (user_id, name, contact, payment_terms, valid_days) VALUES (" + id + ", 'Studio " + name
                    + "', '" + name + "@example.com', 'Lunas', 14)");
            st.execute("INSERT INTO user_profile (user_id, display_name, job, photo) VALUES (" + id + ", 'Nama " + name + "', 'Kerja " + name + "', X'89504E47')");
            st.execute("INSERT INTO gmail_account (user_id, email, client_id, client_secret, refresh_token) VALUES (" + id + ", '" + name
                    + "@gmail.com', 'hash-klien-" + name + "', 'hash-kunci-" + name + "', 'hash-izin-" + name + "')");
            st.execute("INSERT INTO user_pin (user_id, pin_hash) VALUES (" + id + ", 'hash-pin-" + name + "')");
            st.execute("INSERT INTO remember_token (token_hash, user_id, expires_at) VALUES ('hash-token-" + name + "', " + id + ", '2099-01-01T00:00')");
            st.execute("INSERT INTO auth_attempt (user_id, kind, failed) VALUES (" + id + ", 'PIN', 2)");
        }
    }

    /** Isi setiap tabel, satu teks per baris. */
    private static Map<String, List<String>> everything() throws SQLException {
        Map<String, List<String>> all = new TreeMap<>();
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            for (String table : strings(st, "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")) {
                List<String> columns = strings(st, "SELECT name FROM pragma_table_info('" + table + "')");
                all.put(table, strings(st, "SELECT CONCAT_WS('|', " + String.join(", ", columns) + ") FROM " + table));
            }
        }
        return all;
    }

    private static List<String> strings(Statement st, String query) throws SQLException {
        List<String> found = new java.util.ArrayList<>();
        try (ResultSet rs = st.executeQuery(query)) { while (rs.next()) found.add(rs.getString(1)); }
        return found;
    }

    @Test
    void exportContainsOnlyThisAccountWithoutSecrets() throws Exception {
        Map<String, List<String>> before = everything();
        Path file = dir.resolve("ekspor.json");
        AccountData.export(RINA, file);

        String text = Files.readString(file);
        assertFalse(text.contains("budi"), text);
        assertFalse(text.contains("hash-"), "password, PIN, token, dan izin Gmail tidak ikut");
        JsonNode json = new ObjectMapper().readTree(text);
        assertEquals("rina", json.at("/akun/username").asText());
        assertEquals("Studio rina", json.at("/profil_penawaran/name").asText());
        assertEquals("{\"email\":\"rina@gmail.com\"}", json.at("/gmail").toString());
        assertEquals("Proyek rina", json.at("/proyek/0/nama_kategori").asText());
        assertEquals("Catatan \"rina\" é", json.at("/proyek/0/deskripsi").asText());
        assertEquals(1500000, json.at("/proyek/0/fee").asInt());
        assertEquals(List.of(1, 2, 1), List.of(json.at("/proyek").size(), json.at("/tugas").size(), json.at("/log_aktivitas").size()));
        assertEquals(4.5, json.at("/tugas/0/estimasi_jam").asDouble());
        assertTrue(json.at("/tugas/1/deadline").isNull(), "kolom kosong tetap disebut");
        assertEquals("Ringkasan rina", json.at("/log_aktivitas/0/summary").asText());
        assertEquals(before, everything(), "ekspor tidak mengubah apa pun");
    }

    @Test
    void deletingRemovesEverythingOfThisAccountAndNothingElse() throws Exception {
        Map<String, List<String>> expected = everything();
        assertTrue(expected.values().stream().allMatch(rows -> rows.stream().anyMatch(r -> r.contains("rina")) || rows.size() == 2), "setiap tabel terisi");
        expected.replaceAll((table, rows) -> rows.stream().filter(r -> !r.contains("rina") && !r.equals("1|PIN|2")).toList());

        AccountData.delete(RINA);

        assertEquals(expected, everything());
        assertEquals(2, expected.get("task").size(), "tugas Budi tetap ada");
    }

    @Test
    void deletedDataCannotBeReadBackFromTheFile() throws Exception {
        assertTrue(contents().contains("Ringkasan rina"));
        AccountData.delete(RINA);
        assertFalse(contents().contains("rina"), "sisa data masih ada di file database");
        assertTrue(contents().contains("Ringkasan budi"));
    }

    private String contents() throws Exception { return new String(Files.readAllBytes(database), StandardCharsets.ISO_8859_1); }

    @Test
    void aFailedDeletionChangesNothing() throws Exception {
        Map<String, List<String>> before = everything();
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TRIGGER tolak BEFORE DELETE ON users BEGIN SELECT RAISE(ABORT, 'uji'); END");
        }
        assertThrows(SQLException.class, () -> AccountData.delete(RINA));
        assertThrows(SQLException.class, () -> AccountData.delete(99), "akun yang tidak ada");
        assertEquals(before, everything());
    }

    @Test
    void everyTableWithAccountDataIsCovered() throws Exception {
        Set<String> owned = new TreeSet<>();
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            for (String table : everything().keySet()) {
                if (strings(st, "SELECT \"table\" FROM pragma_foreign_key_list('" + table + "')").contains("users")) owned.add(table);
            }
        }
        assertEquals(owned, new TreeSet<>(AccountData.OWNER_COLUMNS.keySet()),
                "tabel baru milik akun harus ditambahkan ke AccountData, supaya ikut dihapus dan dipertimbangkan untuk ekspor");
    }
}
