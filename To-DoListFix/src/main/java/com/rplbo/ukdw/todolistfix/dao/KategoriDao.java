package com.rplbo.ukdw.todolistfix.dao;

import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.ProjectStatus;
import java.sql.SQLException;
import java.util.List;


public interface KategoriDao {
    boolean addKategori(Kategori kategori) throws SQLException;
    boolean updateKategori(Kategori kategori) throws SQLException;
    boolean deleteKategori(Integer id, int userId) throws SQLException;

    /** Yang berjalan dulu, lalu yang selesai, lalu yang lunas. */
    List<Kategori> getKategoriByUserId(int userId) throws SQLException;

    /** @return proyek milik pengguna ini, atau null bila tidak ada. */
    Kategori findKategori(int id, int userId) throws SQLException;

    /** @return false bila proyeknya tidak ada atau {@link ProjectStatus#canBecome} tidak mengizinkannya. */
    boolean updateStatus(int id, int userId, ProjectStatus status) throws SQLException;

    boolean updateRevisiTerpakai(int id, int userId, int jumlah) throws SQLException;

    boolean updateKontak(int id, int userId, String email, String whatsapp) throws SQLException;
}