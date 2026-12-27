package com.rplbo.ukdw.todolistfix.dao;

import com.rplbo.ukdw.todolistfix.model.User;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public interface UserDAO {
    void registerUser(User user) throws SQLException;

    /**
     * Semua akun dengan nama ini, tanpa membedakan spasi di awal dan akhir. Bisa lebih dari satu: versi
     * lama menyimpan "demo" dan "demo " sebagai akun berbeda. Nama yang persis sama ada di urutan pertama.
     */
    List<User> findByName(String username) throws SQLException;

    Optional<User> findById(int id) throws SQLException;
}
