package com.rplbo.ukdw.todolistfix.dao;

import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.ProjectStatus;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class KategoriDAOManager implements KategoriDao {

    /** Isi kolom proyek klien dari baris hasil {@link #SELECT}. */
    private static Kategori withProjectFields(Kategori k, ResultSet rs) throws SQLException {
        k.setClientName(rs.getString("client_name"));
        long fee = rs.getLong("fee");
        k.setFee(rs.wasNull() ? null : fee);
        int revisi = rs.getInt("revisi_kuota");
        k.setRevisiKuota(rs.wasNull() ? null : revisi);
        k.setRevisiTerpakai(rs.getInt("revisi_terpakai"));
        k.setStatus(ProjectStatus.of(rs.getString("status")));
        k.setClientEmail(rs.getString("client_email"));
        k.setClientWhatsapp(rs.getString("client_whatsapp"));
        k.setJumlahTugas(rs.getInt("jumlah_tugas"), rs.getInt("jumlah_selesai"));
        return k;
    }

    private static void setNullableLong(PreparedStatement ps, int idx, Long v) throws SQLException {
        if (v == null) ps.setNull(idx, Types.INTEGER); else ps.setLong(idx, v);
    }

    private static void setNullableInt(PreparedStatement ps, int idx, Integer v) throws SQLException {
        if (v == null) ps.setNull(idx, Types.INTEGER); else ps.setInt(idx, v);
    }

    @Override
    public boolean addKategori(Kategori kategori) throws SQLException {
        String sql = "INSERT INTO kategori (nama_kategori, deskripsi, user_id, client_name, fee, revisi_kuota) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, kategori.getNamaKategori());
            pstmt.setString(2, kategori.getDeskripsi());
            pstmt.setInt(3, kategori.getUserId());
            pstmt.setString(4, kategori.getClientName());
            setNullableLong(pstmt, 5, kategori.getFee());
            setNullableInt(pstmt, 6, kategori.getRevisiKuota());
            int affectedRows = pstmt.executeUpdate();
            if (affectedRows > 0) {
                try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                    if (generatedKeys.next()) {
                        kategori.setId(generatedKeys.getInt(1));
                    }
                }
                return true;
            }
            return false;
        }
    }

    @Override
    public boolean updateKategori(Kategori kategori) throws SQLException {
        String sql = "UPDATE kategori SET nama_kategori = ?, deskripsi = ?, client_name = ?, fee = ?, revisi_kuota = ? WHERE id = ? AND user_id = ?";
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, kategori.getNamaKategori());
            pstmt.setString(2, kategori.getDeskripsi());
            pstmt.setString(3, kategori.getClientName());
            setNullableLong(pstmt, 4, kategori.getFee());
            setNullableInt(pstmt, 5, kategori.getRevisiKuota());
            pstmt.setInt(6, kategori.getId());
            pstmt.setInt(7, kategori.getUserId());
            return pstmt.executeUpdate() > 0;
        }
    }

     @Override
     public boolean deleteKategori(Integer id, int userId) throws SQLException {
         String sql = "DELETE FROM kategori WHERE id = ? AND user_id = ?";
         try (Connection conn = DatabaseUtil.getConnection();
              PreparedStatement pstmt = conn.prepareStatement(sql)) {
             pstmt.setInt(1, id);
             pstmt.setInt(2, userId);
             return pstmt.executeUpdate() > 0;
         }
     }


    private static final String SELECT = "SELECT k.*, "
            + "(SELECT COUNT(*) FROM task t WHERE t.kategori_id = k.id) AS jumlah_tugas, "
            + "(SELECT COUNT(*) FROM task t WHERE t.kategori_id = k.id AND t.progress = 'Selesai') AS jumlah_selesai "
            + "FROM kategori k WHERE k.user_id = ?";

    @Override
    public List<Kategori> getKategoriByUserId(int userId) throws SQLException {
        return query(SELECT + " ORDER BY CASE k.status WHEN 'Selesai' THEN 1 WHEN 'Lunas' THEN 2 ELSE 0 END, k.id", userId);
    }

    @Override
    public Kategori findKategori(int id, int userId) throws SQLException {
        List<Kategori> found = query(SELECT + " AND k.id = ?", userId, id);
        return found.isEmpty() ? null : found.get(0);
    }

    private static List<Kategori> query(String sql, int... args) throws SQLException {
        List<Kategori> projects = new ArrayList<>();
        try (Connection conn = DatabaseUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setInt(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    projects.add(withProjectFields(new Kategori(rs.getInt("id"), rs.getString("nama_kategori"),
                            rs.getString("deskripsi"), rs.getInt("user_id")), rs));
                }
            }
        }
        return projects;
    }

    @Override
    public boolean updateStatus(int id, int userId, ProjectStatus status) throws SQLException {
        // Diperiksa di perintah yang sama, supaya proyek yang sudah lunas tidak bisa berubah lewat jalan lain.
        String allowed = Arrays.stream(ProjectStatus.values()).filter(from -> from.canBecome(status))
                .map(from -> from.stored() == null ? "status IS NULL" : "status = '" + from.stored() + "'")
                .collect(Collectors.joining(" OR "));
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE kategori SET status = ? WHERE id = ? AND user_id = ? AND (" + allowed + ")")) {
            ps.setString(1, status.stored());
            ps.setInt(2, id);
            ps.setInt(3, userId);
            return ps.executeUpdate() > 0;
        }
    }

    @Override
    public boolean updateRevisiTerpakai(int id, int userId, int jumlah) throws SQLException {
        return update("revisi_terpakai = ?", id, userId, jumlah <= 0 ? null : jumlah);
    }

    @Override
    public boolean updateKontak(int id, int userId, String email, String whatsapp) throws SQLException {
        return update("client_email = ?, client_whatsapp = ?", id, userId, email, whatsapp);
    }

    /** @param columns potongan SQL tetap dari kelas ini, bukan masukan pengguna. */
    private static boolean update(String columns, int id, int userId, Object... values) throws SQLException {
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE kategori SET " + columns + " WHERE id = ? AND user_id = ?")) {
            int i = 1;
            for (Object value : values) ps.setObject(i++, value);
            ps.setInt(i++, id);
            ps.setInt(i, userId);
            return ps.executeUpdate() > 0;
        }
    }
}
