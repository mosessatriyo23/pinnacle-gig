package com.rplbo.ukdw.todolistfix.dao;

import com.rplbo.ukdw.todolistfix.model.User;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserDAOManager implements UserDAO {

    @Override
    public void registerUser(User user) throws SQLException {
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("INSERT INTO users(username, password) VALUES(?, ?)")) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getPassword());
            ps.executeUpdate();
        }
    }

    @Override
    public List<User> findByName(String username) throws SQLException {
        return query("WHERE username = ? OR TRIM(username) = ? ORDER BY username = ? DESC, id",
                username, username.trim(), username);
    }

    @Override
    public Optional<User> findById(int id) throws SQLException {
        return query("WHERE id = ?", id).stream().findFirst();
    }

    private static List<User> query(String condition, Object... values) throws SQLException {
        List<User> found = new ArrayList<>();
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT id, username, password FROM users " + condition)) {
            for (int i = 0; i < values.length; i++) ps.setObject(i + 1, values[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    User user = new User(rs.getString("username"), rs.getString("password"));
                    user.setId(rs.getInt("id"));
                    found.add(user);
                }
            }
        }
        return found;
    }
}
