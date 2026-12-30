package com.rplbo.ukdw.todolistfix.dao;

import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanExecutor;
import com.rplbo.ukdw.todolistfix.agent.RiskLevel;
import com.rplbo.ukdw.todolistfix.agent.AgentTool;
import com.rplbo.ukdw.todolistfix.agent.ToolContext;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.ProjectStatus;
import com.rplbo.ukdw.todolistfix.util.AccountData;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.count;
import static com.rplbo.ukdw.todolistfix.FxTestSupport.sql;
import static com.rplbo.ukdw.todolistfix.FxTestSupport.useTemporaryDatabase;
import static org.junit.jupiter.api.Assertions.*;

/** Status, hitungan revisi, dan kontak klien di data proyek. */
class ProjectDataTest {

    @TempDir
    Path tmp;
    private final KategoriDao dao = new KategoriDAOManager();

    @BeforeEach
    void setUp() throws Exception {
        useTemporaryDatabase(tmp);
        sql("INSERT INTO users (id, username, password) VALUES (2, 'budi', 'x')");
        sql("INSERT INTO kategori (id, nama_kategori, deskripsi, user_id, client_name, fee, revisi_kuota) VALUES (1, 'Branding', 'Logo', 1, 'Kopi Senja', 2000000, 2)");
    }

    @AfterEach
    void tearDown() { SessionHelper.setCurrentUser(-1); }

    @Test
    void anOldDatabaseKeepsItsProjects() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + tmp.resolve("lama.sqlite")); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE kategori (id INTEGER PRIMARY KEY AUTOINCREMENT, nama_kategori TEXT NOT NULL, deskripsi TEXT, user_id INTEGER, "
                    + "client_name TEXT, fee INTEGER, revisi_kuota INTEGER, scope_json TEXT)");
            st.execute("INSERT INTO kategori VALUES (7, 'Proyek lama', 'Isi', 1, 'Bu Rina', 750000, 3, '[\"Logo\"]')");
            DatabaseUtil.initializeDatabase(c);
            DatabaseUtil.initializeDatabase(c); // dibuka lagi: tidak ada yang berubah
            try (ResultSet rs = st.executeQuery("SELECT * FROM kategori")) {
                assertTrue(rs.next());
                assertEquals(List.of("7", "Proyek lama", "Isi", "1", "Bu Rina", "750000", "3", "[\"Logo\"]"),
                        List.of(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getString(8)));
                assertEquals(ProjectStatus.BERJALAN, ProjectStatus.of(rs.getString("status")));
                assertNull(rs.getString("revisi_terpakai"));
                assertNull(rs.getString("client_email"));
                assertFalse(rs.next());
            }
        }
    }

    @Test
    void editingTheProjectKeepsStatusRevisionsAndContact() throws Exception {
        assertTrue(dao.updateStatus(1, 1, ProjectStatus.SELESAI));
        assertTrue(dao.updateRevisiTerpakai(1, 1, 1));
        assertTrue(dao.updateKontak(1, 1, "rina@contoh.com", "0812-3456-7890"));
        // Form edit membuat objek baru yang hanya berisi kolom di formnya.
        Kategori edited = new Kategori(1, "Branding baru", "Logo", 1);
        edited.setFee(3_000_000L);
        assertTrue(dao.updateKategori(edited));

        Kategori now = dao.findKategori(1, 1);
        assertEquals("Branding baru", now.getNamaKategori());
        assertEquals(3_000_000L, now.getFee());
        assertEquals(ProjectStatus.SELESAI, now.getStatus());
        assertEquals(1, now.getRevisiTerpakai());
        assertEquals("rina@contoh.com", now.getClientEmail());
        assertEquals("0812-3456-7890", now.getClientWhatsapp());

        dao.updateStatus(1, 1, ProjectStatus.BERJALAN);
        assertEquals(1, count("SELECT COUNT(*) FROM kategori WHERE id = 1 AND status IS NULL"));
    }

    @Test
    void anotherAccountCannotReadOrChangeTheProject() throws Exception {
        assertNull(dao.findKategori(1, 2));
        assertFalse(dao.updateStatus(1, 2, ProjectStatus.LUNAS));
        assertFalse(dao.updateRevisiTerpakai(1, 2, 5));
        assertFalse(dao.updateKontak(1, 2, "x@contoh.com", null));
        Kategori mine = dao.findKategori(1, 1);
        assertEquals(ProjectStatus.BERJALAN, mine.getStatus());
        assertEquals(0, mine.getRevisiTerpakai());
        assertNull(mine.getClientEmail());
    }

    @Test
    void runningProjectsComeFirstAndTheirTasksAreCounted() throws Exception {
        sql("INSERT INTO kategori (id, nama_kategori, user_id, status) VALUES (2, 'Lunas', 1, 'Lunas'), (3, 'Selesai', 1, 'Selesai'), (4, 'Baru', 1, NULL)");
        sql("INSERT INTO task (judul, prioritas, idUser, kategori_id, progress) VALUES ('a', 0, 1, 1, 'Selesai'), ('b', 0, 1, 1, NULL), ('c', 0, 1, 1, 'Belum Selesai')");
        List<Kategori> all = dao.getKategoriByUserId(1);
        assertEquals(List.of("Branding", "Baru", "Selesai", "Lunas"), all.stream().map(Kategori::getNamaKategori).toList());
        assertEquals(3, all.get(0).getJumlahTugas());
        assertEquals(1, all.get(0).getJumlahTugasSelesai());
    }

    /** Semua yang bisa dibaca agen berakhir di permintaan ke Claude. */
    @Test
    void theContactNeverReachesTheAgent() throws Exception {
        dao.updateKontak(1, 1, "rahasia@contoh.com", "0812-9999-0000");
        sql("INSERT INTO task (judul, prioritas, idUser, kategori_id, deadline) VALUES ('Logo', 0, 1, 1, '2027-01-04T17:00')");
        StringBuilder seen = new StringBuilder();
        try (Connection c = DatabaseUtil.getConnection()) {
            for (String name : List.of("list_projects", "list_tasks", "check_capacity")) {
                AgentTool tool = PinnacleTools.registry().get(name).orElseThrow();
                assertEquals(RiskLevel.READ, tool.risk());
                seen.append(tool.execute(new ToolContext(1, c, tmp), name.equals("check_capacity")
                        ? Map.of("start_date", "2027-01-04", "end_date", "2027-01-10") : Map.of()));
            }
        }
        assertTrue(seen.toString().contains("Branding"), seen.toString());
        assertFalse(seen.toString().contains("rahasia") || seen.toString().contains("9999"), seen.toString());
    }

    @Test
    void aPaidProjectIsLocked() throws Exception {
        assertFalse(dao.updateStatus(1, 1, ProjectStatus.LUNAS), "harus lewat Selesai dulu");
        assertTrue(dao.updateStatus(1, 1, ProjectStatus.SELESAI));
        assertTrue(dao.updateStatus(1, 1, ProjectStatus.BERJALAN));
        assertTrue(dao.updateStatus(1, 1, ProjectStatus.SELESAI));
        assertTrue(dao.updateStatus(1, 1, ProjectStatus.LUNAS));
        assertFalse(dao.updateStatus(1, 1, ProjectStatus.SELESAI));
        assertFalse(dao.updateStatus(1, 1, ProjectStatus.BERJALAN));
        assertEquals(ProjectStatus.LUNAS, dao.findKategori(1, 1).getStatus());
    }

    @Test
    void theExportContainsTheNewFields() throws Exception {
        dao.updateStatus(1, 1, ProjectStatus.SELESAI);
        dao.updateStatus(1, 1, ProjectStatus.LUNAS);
        dao.updateKontak(1, 1, "rina@contoh.com", null);
        Path file = tmp.resolve("data.json");
        AccountData.export(1, file);
        String json = Files.readString(file);
        assertTrue(json.contains("rina@contoh.com") && json.contains("Lunas"), json);
        AccountData.delete(1);
        assertEquals(0, count("SELECT COUNT(*) FROM kategori WHERE client_email IS NOT NULL"));
    }

    /** Membatalkan proyek buatan agen tidak boleh menghapus status atau kontak yang ditambahkan pengguna. */
    @Test
    void undoStopsWhenTheUserHasUsedTheProject() throws Exception {
        PlanExecutor executor = new PlanExecutor(DatabaseUtil::getConnection, tmp.resolve("out"), PinnacleTools.registry(), () -> LocalDate.of(2027, 1, 4));
        executor.execute("r1", List.of(project("Dipakai")), 1, false);
        executor.execute("r2", List.of(project("Dari log lama")), 1, false);
        dao.updateKontak(dao.getKategoriByUserId(1).stream().filter(k -> k.getNamaKategori().equals("Dipakai")).findFirst().orElseThrow().getId(), 1, "a@contoh.com", null);
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> executor.undoRun("r1", 1));
        assertTrue(e.getMessage().contains("sudah diubah sejak dibuat agen"), e.getMessage());

        // Log dari versi sebelumnya belum mengenal kolom baru; proyek yang tidak disentuh tetap bisa dibatalkan.
        sql("UPDATE agent_log SET undo_json = replace(replace(replace(replace(undo_json, ',\"status\":\"\"', ''), ',\"revisi_terpakai\":\"\"', ''), "
                + "',\"client_email\":\"\"', ''), ',\"client_whatsapp\":\"\"', '') WHERE run_id = 'r2'");
        assertEquals(1, count("SELECT COUNT(*) FROM agent_log WHERE run_id = 'r2' AND undo_json LIKE '%scope_json%' AND undo_json NOT LIKE '%client_email%'"));
        assertEquals(1, executor.undoRun("r2", 1));
        assertEquals(0, count("SELECT COUNT(*) FROM kategori WHERE nama_kategori = 'Dari log lama'"));
    }

    private static PendingAction project(String name) {
        PendingAction action = new PendingAction(1, PinnacleTools.registry().get("create_project").orElseThrow(), Map.of("name", name, "client_name", "Bu Rina"), "");
        action.approve();
        return action;
    }
}
