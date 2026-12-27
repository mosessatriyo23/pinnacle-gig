package com.rplbo.ukdw.todolistfix.dao;

import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Lapisan data (DAO) terhadap database SQLite sementara: foreign key, isolasi pengguna, migrasi. */
class DaoTest {

    private static final int RINA = 1;
    private static final int BUDI = 2;

    @TempDir
    Path tmp;
    private String url;
    private final KategoriDAOManager kategoriDao = new KategoriDAOManager();
    private final TaskDAOManager taskDao = new TaskDAOManager();

    @BeforeEach
    void setUp() throws Exception {
        url = "jdbc:sqlite:" + tmp.resolve("dao.sqlite").toString().replace('\\', '/');
        DatabaseUtil.useDatabaseUrlForTests(url);
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            DatabaseUtil.initializeDatabase(c);
            st.execute("INSERT INTO users (id, username, password) VALUES (1, 'rina', 'x'), (2, 'budi', 'x')");
        }
    }

    private int addProject(String name, int userId) throws SQLException {
        Kategori k = new Kategori(name, "deskripsi", userId);
        k.setClientName("Klien " + name);
        k.setFee(1_000_000L);
        assertTrue(kategoriDao.addKategori(k));
        return kategoriDao.getKategoriByUserId(userId).stream()
                .filter(p -> p.getNamaKategori().equals(name)).findFirst().orElseThrow().getId();
    }

    private Task addTask(String title, Integer projectId, int userId) throws SQLException {
        Task t = new Task(title, "", projectId, false, userId, LocalDateTime.of(2027, 1, 10, 17, 0), "Belum Selesai");
        t.setEstimasiJam(3.0);
        assertTrue(taskDao.addTask(t));
        return taskDao.getAllTasksByUserId(userId).stream()
                .filter(x -> x.getJudul().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void everyDaoConnectionEnforcesForeignKeys() throws Exception {
        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA foreign_keys")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1));
        }
    }

    @Test
    void deletingProjectLeavesItsTasksWithoutProject() throws Exception {
        int project = addProject("Website Batik", RINA);
        Task task = addTask("Wireframe", project, RINA);

        assertTrue(kategoriDao.deleteKategori(project, RINA));

        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT kategori_id FROM task WHERE id = " + task.getId())) {
            assertTrue(rs.next(), "tugas tetap ada");
            rs.getInt(1);
            assertTrue(rs.wasNull(), "kategori_id menjadi NULL, bukan menunjuk proyek yang sudah dihapus");
        }
    }

    @Test
    void taskCannotPointToMissingProject() {
        Task ghost = new Task("Hantu", "", 999, false, RINA, LocalDateTime.of(2027, 1, 1, 9, 0), "Belum Selesai");
        assertThrows(SQLException.class, () -> taskDao.addTask(ghost));
    }

    @Test
    void usersOnlySeeAndChangeTheirOwnData() throws Exception {
        int rinaProject = addProject("Proyek Rina", RINA);
        Task rinaTask = addTask("Tugas Rina", rinaProject, RINA);
        addProject("Proyek Budi", BUDI);

        assertEquals(List.of("Proyek Rina"),
                kategoriDao.getKategoriByUserId(RINA).stream().map(Kategori::getNamaKategori).toList());
        assertTrue(taskDao.getAllTasksByUserId(BUDI).isEmpty());

        assertFalse(kategoriDao.deleteKategori(rinaProject, BUDI), "Budi tidak bisa menghapus proyek Rina");
        assertFalse(taskDao.deleteTask(rinaTask.getId(), BUDI), "Budi tidak bisa menghapus tugas Rina");
        assertFalse(taskDao.updateTaskProgress(rinaTask.getId(), "Selesai", BUDI));
        assertNull(kategoriDao.getKategoriByIdAndUserIdWithTasks(rinaProject, BUDI));

        assertEquals(1, kategoriDao.getKategoriByUserId(RINA).size());
        assertEquals(1, taskDao.getAllTasksByUserId(RINA).size());
    }

    @Test
    void activeTasksAreOrderedByNearestDeadline() throws Exception {
        String[][] rows = {{"Tanpa", null, "0"}, {"Februari", "2027-02-01T23:59", "0"}, {"Kosong", "", "0"}, {"Lewat", "2026-12-01T00:00", "0"},
                {"Januari biasa", "2027-01-05T23:59", "0"}, {"Januari penting", "2027-01-05T23:59", "1"}};
        try (Connection c = DatabaseUtil.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO task (judul, idUser, deadline, prioritas) VALUES (?, 1, ?, ?)")) {
            for (String[] row : rows) {
                ps.setString(1, row[0]);
                ps.setString(2, row[1]);
                ps.setInt(3, Integer.parseInt(row[2]));
                ps.executeUpdate();
            }
        }
        assertEquals(List.of("Lewat", "Januari penting", "Januari biasa", "Februari", "Tanpa", "Kosong"),
                taskDao.getAllTasksByUserId(RINA).stream().map(Task::getJudul).toList());
    }

    @Test
    void completingTaskMovesItToArchiveCount() throws Exception {
        Task task = addTask("Kirim invoice", null, RINA);
        assertEquals(0, taskDao.getFinishedTasksByUserId(RINA).size());
        assertTrue(taskDao.updateTaskProgress(task.getId(), "Selesai", RINA));
        assertEquals(1, taskDao.getFinishedTasksByUserId(RINA).size());
    }

    @Test
    void migrationClearsOrphansAndIsIdempotent() throws Exception {
        int project = addProject("Lama", RINA);
        Task task = addTask("Tugas lama", project, RINA);
        // Simulasikan data dari versi lama: proyek dihapus lewat koneksi tanpa foreign key.
        try (Connection raw = DriverManager.getConnection(url); Statement st = raw.createStatement()) {
            st.execute("DELETE FROM kategori WHERE id = " + project);
        }

        for (int i = 0; i < 2; i++) {
            try (Connection c = DatabaseUtil.getConnection()) {
                DatabaseUtil.initializeDatabase(c);
            }
        }

        try (Connection c = DatabaseUtil.getConnection(); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT kategori_id FROM task WHERE id = " + task.getId())) {
                assertTrue(rs.next());
                rs.getInt(1);
                assertTrue(rs.wasNull());
            }
            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' "
                    + "AND name IN ('idx_task_user_deadline', 'idx_task_kategori', 'idx_kategori_user', 'idx_agent_log_user_run')")) {
                assertTrue(rs.next());
                assertEquals(4, rs.getInt(1));
            }
            try (ResultSet rs = st.executeQuery("PRAGMA foreign_key_check")) {
                assertFalse(rs.next(), "tidak ada pelanggaran foreign key yang tersisa");
            }
        }
    }
}
