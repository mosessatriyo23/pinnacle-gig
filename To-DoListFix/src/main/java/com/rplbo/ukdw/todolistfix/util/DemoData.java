package com.rplbo.ukdw.todolistfix.util;

import org.mindrot.jbcrypt.BCrypt;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;

/**
 * Data contoh (fiktif) untuk demo dan penjurian. Hanya diisi ke database yang belum punya pengguna,
 * jadi tidak pernah menyentuh data asli. Semua nama klien dan proyek di sini rekaan.
 * Tanggal dihitung relatif dari hari ini supaya kalender dan kapasitas selalu terlihat hidup.
 */
public final class DemoData {

    public static final String USERNAME = "demo";
    public static final String PASSWORD = "pinnacle123";

    private DemoData() {}

    public static void seedIfEmpty(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            if (rs.next() && rs.getInt(1) > 0) return;
        }
        boolean auto = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            int userId = insert(conn, "INSERT INTO users(username, password) VALUES (?, ?)",
                    USERNAME, BCrypt.hashpw(PASSWORD, BCrypt.gensalt()));

            int batik = project(conn, userId, "Website Katalog Batik Lestari", "Batik Lestari",
                    "Website katalog 40 produk + halaman toko", 7_500_000, 3);
            int warung = project(conn, userId, "Konten IG Warung Nusantara", "Warung Nusantara",
                    "12 feed + 4 reels per bulan", 3_000_000, 2);
            int studio = project(conn, userId, "Rebranding Studio Yoga Lentera", "Studio Lentera",
                    "Logo, palet warna, dan brand guideline", 5_000_000, 2);
            int admin = project(conn, userId, "Administrasi", null, "Invoice, pajak, dan portofolio", null, null);

            new QuotationProfile("Studio Pinnacle (contoh)", "demo@example.com", "Bank Contoh 000-000-0000 a.n. Studio Pinnacle",
                    "50% di awal, 50% setelah pekerjaan selesai", 14, null, null).save(conn, userId);

            LocalDate t = LocalDate.now();
            task(conn, userId, batik, "Wireframe halaman katalog", t.plusDays(3), 12, true, false);
            task(conn, userId, batik, "Integrasi tombol WhatsApp order", t.plusDays(8), 6, false, false);
            task(conn, userId, batik, "Foto produk: seleksi & edit", t.plusDays(12), 10, false, false);
            task(conn, userId, warung, "Kalender konten bulan depan", t.plusDays(2), 4, true, false);
            task(conn, userId, warung, "Desain 6 feed minggu ini", t.plusDays(5), 9, false, false);
            task(conn, userId, warung, "Edit 2 reels menu baru", t.plusDays(6), 6, false, false);
            task(conn, userId, studio, "Moodboard & riset kompetitor", t.minusDays(2), 5, false, true);
            task(conn, userId, studio, "3 konsep logo", t.plusDays(9), 14, true, false);
            task(conn, userId, admin, "Kirim invoice termin 1 Batik Lestari", t.plusDays(1), 1, true, false);
            task(conn, userId, admin, "Update portofolio Behance", t.plusDays(15), 5, false, false);
            conn.commit();
            AppLog.info("Akun dan data contoh dibuat");
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(auto);
        }
    }

    private static int project(Connection c, int userId, String name, String client, String desc,
                               Integer fee, Integer revisi) throws SQLException {
        return insert(c, "INSERT INTO kategori(nama_kategori, deskripsi, user_id, client_name, fee, revisi_kuota) "
                + "VALUES (?, ?, ?, ?, ?, ?)", name, desc, userId, client, fee, revisi);
    }

    private static void task(Connection c, int userId, int projectId, String title, LocalDate deadline,
                             double hours, boolean priority, boolean done) throws SQLException {
        insert(c, "INSERT INTO task(judul, deskripsi, kategori_id, prioritas, idUser, deadline, progress, estimasi_jam) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                title, "", projectId, priority, userId, deadline.atTime(17, 0).toString(),
                done ? "Selesai" : "Belum Selesai", hours);
    }

    private static int insert(Connection c, String sql, Object... values) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < values.length; i++) ps.setObject(i + 1, values[i]);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getInt(1) : -1;
            }
        }
    }
}
