package com.rplbo.ukdw.todolistfix.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

public class DatabaseUtil {
    /** Lokasi data aplikasi: folder pengguna, supaya tetap bisa ditulis saat aplikasi diinstal. */
    public static final Path DATA_DIR = Path.of(System.getProperty("user.home"), "PinnacleGig");
    private static final Path DB_FILE = DATA_DIR.resolve("pinnacle.sqlite");
    private static final Path LEGACY_DB = Path.of("UserDB.sqlite");

    // Bisa diganti lewat -Dpinnacle.db.url=... (misalnya untuk pengujian dengan database sementara)
    private static volatile String DB_URL = System.getProperty("pinnacle.db.url", defaultUrl());

    private static String defaultUrl() {
        try {
            Files.createDirectories(DATA_DIR);
            // Versi lama menyimpan database di folder kerja; bawa datanya sekali saat pertama pindah.
            if (!Files.exists(DB_FILE) && Files.isRegularFile(LEGACY_DB)) {
                Files.copy(LEGACY_DB, DB_FILE);
                System.out.println("Database lama disalin ke " + DB_FILE);
            }
        } catch (IOException e) {
            System.err.println("Tidak bisa menyiapkan folder data: " + e.getMessage());
        }
        return "jdbc:sqlite:" + DB_FILE.toAbsolutePath().toString().replace('\\', '/');
    }

    static {
        try {
            Class.forName("org.sqlite.JDBC");
            System.out.println("SQLite JDBC driver successfully loaded");
        } catch (ClassNotFoundException e) {
            System.err.println("FATAL ERROR: SQLite JDBC driver not found");
            System.exit(1);
        }
    }

    /** File kunci satu instance, di samping file database yang dipakai. */
    public static Path lockFile() {
        String prefix = "jdbc:sqlite:";
        if (DB_URL.startsWith(prefix) && !DB_URL.contains(":memory:")) {
            return Path.of(DB_URL.substring(prefix.length()) + ".lock");
        }
        return DATA_DIR.resolve(".lock");
    }

    public static Connection getConnection() throws SQLException {
        return open(DB_URL);
    }

    /**
     * Membuka koneksi SQLite dengan foreign key aktif. SQLite mematikan foreign key per koneksi
     * secara default, jadi pengaturan ini harus ada di setiap koneksi, bukan hanya saat inisialisasi.
     */
    public static Connection open(String url) throws SQLException {
        Properties props = new Properties();
        props.setProperty("foreign_keys", "true");
        props.setProperty("busy_timeout", "3000"); // tunggu sebentar bila koneksi lain sedang menulis
        return DriverManager.getConnection(url, props);
    }

    /** Hanya untuk pengujian: arahkan semua DAO ke database sementara. */
    public static void useDatabaseUrlForTests(String url) {
        DB_URL = url;
    }

    public static void initializeDatabase() {
        try (Connection conn = getConnection()) {
            initializeDatabase(conn);
            // Database baru (belum ada pengguna sama sekali) diisi akun dan data contoh.
            if (!"false".equalsIgnoreCase(System.getProperty("pinnacle.demo"))) {
                DemoData.seedIfEmpty(conn);
            }
        } catch (SQLException e) {
            System.err.println("Database initialization failed: " + e.getMessage());
            throw new RuntimeException("Database initialization failed", e);
        }
    }

    public static void initializeDatabase(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {

            stmt.execute("PRAGMA foreign_keys = ON");

            stmt.execute("CREATE TABLE IF NOT EXISTS users (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "username TEXT UNIQUE NOT NULL, " +
                    "password TEXT NOT NULL)");

            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS kategori (" +
                            "  id             INTEGER PRIMARY KEY AUTOINCREMENT, " +
                            "  nama_kategori  TEXT    NOT NULL, " +
                            "  deskripsi      TEXT, " +
                            "  user_id        INTEGER NOT NULL, " +
                            "  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE" +
                            ")"
            );

// ===== TABEL TASK =====
            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS task (" +
                            "  id          INTEGER PRIMARY KEY AUTOINCREMENT, " +
                            "  judul       TEXT    NOT NULL, " +
                            "  deskripsi   TEXT, " +
                            "  kategori_id INTEGER, " +
                            "  prioritas   BOOLEAN NOT NULL DEFAULT 0, " +
                            "  idUser      INTEGER NOT NULL, " +
                            "  deadline    TEXT, " +
                            "  progress    TEXT    DEFAULT 'Belum Selesai', " +
                            "  FOREIGN KEY (kategori_id) REFERENCES kategori(id) ON DELETE SET NULL, " +
                            "  FOREIGN KEY (idUser)      REFERENCES users(id)    ON DELETE CASCADE" +
                            ")"
            );

            // ===== Pinnacle Gig: kategori diperluas jadi proyek klien, task punya estimasi jam =====
            addColumnIfMissing(conn, "kategori", "client_name", "TEXT");
            addColumnIfMissing(conn, "kategori", "fee", "INTEGER");
            addColumnIfMissing(conn, "kategori", "revisi_kuota", "INTEGER");
            addColumnIfMissing(conn, "kategori", "scope_json", "TEXT");
            addColumnIfMissing(conn, "task", "estimasi_jam", "REAL");

            // ===== Audit log semua aksi agen =====
            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS agent_log (" +
                            "  id         INTEGER PRIMARY KEY AUTOINCREMENT, " +
                            "  run_id     TEXT, " +
                            "  user_id    INTEGER NOT NULL, " +
                            "  tool_name  TEXT NOT NULL, " +
                            "  risk       TEXT NOT NULL, " +
                            "  input_json TEXT, " +
                            "  summary    TEXT, " +
                            "  status     TEXT NOT NULL, " + // REJECTED/EXECUTED/FAILED/UNDONE
                            "  result     TEXT, " +
                            "  undo_json  TEXT, " +   // kondisi sebelum aksi, untuk tombol Undo
                            "  created_at TEXT NOT NULL, " +
                            "  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE" +
                            ")"
            );

            addColumnIfMissing(conn, "agent_log", "undo_json", "TEXT");

            // PIN untuk menyetujui aksi EXTERNAL (disimpan sebagai hash bcrypt)
            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS user_pin (" +
                            "  user_id  INTEGER PRIMARY KEY, " +
                            "  pin_hash TEXT NOT NULL, " +
                            "  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE" +
                            ")"
            );

            // Token "Ingat saya": hanya hash-nya yang disimpan.
            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS remember_token (" +
                            "  token_hash TEXT PRIMARY KEY, " +
                            "  user_id    INTEGER NOT NULL, " +
                            "  expires_at TEXT NOT NULL, " +
                            "  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE" +
                            ")"
            );

            // Data lama yang dibuat saat foreign key belum aktif: tugas yang menunjuk proyek
            // yang sudah dihapus dijadikan "tanpa proyek". Aman dijalankan berulang kali.
            stmt.executeUpdate("UPDATE task SET kategori_id = NULL "
                    + "WHERE kategori_id IS NOT NULL AND kategori_id NOT IN (SELECT id FROM kategori)");

            stmt.execute("CREATE INDEX IF NOT EXISTS idx_task_user_deadline ON task(idUser, deadline)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_task_kategori ON task(kategori_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_kategori_user ON kategori(user_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_agent_log_user_run ON agent_log(user_id, run_id)");

            System.out.println("SQLite database initialized successfully");
        }
    }

    private static void addColumnIfMissing(Connection conn, String table, String column, String type) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) return;
            }
        }
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }
}
