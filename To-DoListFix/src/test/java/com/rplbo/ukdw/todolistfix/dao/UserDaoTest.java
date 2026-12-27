package com.rplbo.ukdw.todolistfix.dao;

import com.rplbo.ukdw.todolistfix.model.User;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** F-10: penyimpanan akun. */
class UserDaoTest {

    @TempDir
    Path tmp;
    private final UserDAO userDao = new UserDAOManager();

    @BeforeEach
    void setUp() throws Exception {
        DatabaseUtil.useDatabaseUrlForTests("jdbc:sqlite:" + tmp.resolve("user.sqlite").toString().replace('\\', '/'));
        try (Connection c = DatabaseUtil.getConnection()) {
            DatabaseUtil.initializeDatabase(c);
        }
    }

    private List<String> names(String typed) throws SQLException {
        return userDao.findByName(typed).stream().map(User::getUsername).toList();
    }

    @Test
    void savedAccountsCanBeFoundAgain() throws Exception {
        userDao.registerUser(new User("rina", "hash-rina"));
        userDao.registerUser(new User("budi", "hash-budi"));
        User found = userDao.findByName("budi").get(0);
        assertEquals("hash-budi", found.getPassword());
        assertEquals("budi", userDao.findById(found.getId()).orElseThrow().getUsername());
        assertTrue(userDao.findById(999).isEmpty());
        assertEquals(List.of(), names("siapa"));
    }

    @Test
    void aNameCanOnlyBeUsedOnce() throws Exception {
        userDao.registerUser(new User("rina", "a"));
        assertThrows(SQLException.class, () -> userDao.registerUser(new User("rina", "b")));
        assertEquals("a", userDao.findByName("rina").get(0).getPassword());
    }

    /** Versi lama menyimpan "sari" dan "sari " sebagai dua akun; yang diketik persis didahulukan. */
    @Test
    void oldNamesWithSpacesAreFoundWithTheExactOneFirst() throws Exception {
        userDao.registerUser(new User("sari ", "lama"));
        userDao.registerUser(new User("sari", "baru"));
        assertEquals(List.of("sari", "sari "), names("sari"));
        assertEquals(List.of("sari ", "sari"), names("sari "));
    }

    @Test
    void quotesInNamesAreOnlyText() throws Exception {
        userDao.registerUser(new User("rina", "a"));
        assertEquals(List.of(), names("x' OR '1'='1"));
        userDao.registerUser(new User("o'neil", "b"));
        assertEquals(List.of("o'neil"), names("o'neil"));
    }
}
